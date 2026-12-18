/* LEGACY-KOORDINATOR: Nur Übergangsbrücke zur SpielSitzung; keine neuen Regeln ergänzen. */
package de.teutonstudio.zentralbank.datenbank

import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheZeichnung
import de.teutonstudio.zentralbank.anwendung.BotHandelsergebnis
import de.teutonstudio.zentralbank.fachlogik.modell.HandelsAngebotId
import de.teutonstudio.zentralbank.anwendung.botHandel
import de.teutonstudio.zentralbank.anwendung.botAngeboteEinholen
import de.teutonstudio.zentralbank.anwendung.bauangeboteEinholen
import de.teutonstudio.zentralbank.anwendung.BotKoordinator
import de.teutonstudio.zentralbank.anwendung.BotStatus
import de.teutonstudio.zentralbank.fachlogik.auswertung.TruppenWege
import android.app.Application
import android.util.Log
import de.teutonstudio.zentralbank.BuildConfig

import de.teutonstudio.zentralbank.daten.RoomSpielPersistenz
import de.teutonstudio.zentralbank.daten.zuordnung.zuSpiel
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoff
import de.teutonstudio.zentralbank.daten.zuordnung.zuRohstoffe
import de.teutonstudio.zentralbank.daten.zuordnung.zuSpielZustand
import de.teutonstudio.zentralbank.daten.zuordnung.zuGeld
import de.teutonstudio.zentralbank.daten.zuordnung.alsSchnellstartSpiel
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilArt
import de.teutonstudio.zentralbank.fachlogik.start.SpielVorlagen
import de.teutonstudio.zentralbank.anwendung.SpielSitzung
import de.teutonstudio.zentralbank.anwendung.alleinspielKopie
import de.teutonstudio.zentralbank.anwendung.Vertragszeichen
import de.teutonstudio.zentralbank.fachlogik.engine.SpielSchrittErgebnis
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerSteuerung
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld
import de.teutonstudio.zentralbank.fachlogik.modell.VerbindlichkeitId
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheId
import de.teutonstudio.zentralbank.fachlogik.modell.KontoId
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerStil
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsMenueAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsMenueBereich as DomainAktionsBereich
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsMenueEintrag as DomainAktionsEintrag
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsMenueAktion
import de.teutonstudio.zentralbank.fachlogik.modell.pruefePasswort
import de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt
import de.teutonstudio.zentralbank.anwendung.GespeichertesSpiel
import de.teutonstudio.zentralbank.anwendung.SpielerArbeitsbereichDatensatz
import de.teutonstudio.zentralbank.anwendung.AKTUELLE_ENGINE_VERSION
import de.teutonstudio.zentralbank.anwendung.AKTUELLE_SPIELSTAND_SCHEMA_VERSION
import de.teutonstudio.zentralbank.anwendung.SpielAblage
import de.teutonstudio.zentralbank.anwendung.SpielstandUebersicht
import de.teutonstudio.zentralbank.schnittstelle.domain.SpielUebersichtZustand
import de.teutonstudio.zentralbank.schnittstelle.domain.zuSpielUebersichtZustand
import de.teutonstudio.zentralbank.schnittstelle.kategorien.AktionsBestaetigung
import de.teutonstudio.zentralbank.schnittstelle.kategorien.AktionsBereich
import de.teutonstudio.zentralbank.schnittstelle.kategorien.AktionsBereichEintrag
import de.teutonstudio.zentralbank.schnittstelle.kategorien.AktionsMenueNavigationZiel
import de.teutonstudio.zentralbank.schnittstelle.kategorien.AktionsMenueZustand
import de.teutonstudio.zentralbank.schnittstelle.kategorien.AngezeigteAktion
import de.teutonstudio.zentralbank.spielui.LokaleSpielUiSitzung
import de.teutonstudio.zentralbank.spielui.SpielUiSitzung
import de.teutonstudio.zentralbank.spielui.SPIEL_EVENT_SCHEMA_VERSION
import de.teutonstudio.zentralbank.spielui.SpielEventArbeitsbereich
import de.teutonstudio.zentralbank.spielui.SpielEventArbeitsbereichCodec
import de.teutonstudio.zentralbank.spielui.SpielEventReducer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

internal fun SpielSitzung.marktangebotAnwenden(
    angebot: SpielAktion.HandelsangebotErstellen,
    gegenzeichnung: String?,
): Result<SpielSchrittErgebnis> = runCatching {
    val stand = zustand
    require(stand.mk3 && stand.aktiverSpieler == angebot.spieler && planFuer(angebot.spieler) != null) {
        "Der Handelsentwurf passt nicht mehr zum laufenden Zug."
    }
    val partner = stand.spieler.single { it.id == angebot.empfaenger }
    require(Vertragszeichen.gueltig(angebot.kuerzel)) { "Die Freigabe des Angebots fehlt." }
    if (partner.steuerung == SpielerSteuerung.MENSCH) {
        require(gegenzeichnung != null && Vertragszeichen.gueltig(gegenzeichnung)) { "Die Gegenzeichnung fehlt." }
        lokalerVertrag(angebot, gegenzeichnung).getOrThrow()
    } else {
        require(gegenzeichnung == null) { "Ein Bot entscheidet selbst über das Angebot." }
        planungsAktionAnwenden(angebot).getOrThrow()
    }
}

class LegacySpielKoordinator(
    private val application: Application,
    private val scope: CoroutineScope,
) {

    private lateinit var tabellenSpeicher: ZentralbankSpeicher
    private lateinit var spielAblage: SpielAblage
    private val datenbankBereit = CompletableDeferred<Unit>()
    private val ablageReihenfolge = SpielstandAblageReihenfolge()
    private val naechsteAblageAenderung = AtomicLong()

    private val _spielDatenListe = MutableStateFlow<Map<SpielDaten,List<SpeicherDaten>>>(emptyMap())
    private val testSpielstandUebersicht = SpielstandUebersicht(
        id = -1,
        spielerNamen = testSpielerNamen,
        runde = TESTSPIEL_RUNDE,
    )
    private val _spielstaende = MutableStateFlow(listOf(testSpielstandUebersicht))
    private val _spielZustand = MutableStateFlow<SpielZustand?>(null)
    private val _rundenZustaende = MutableStateFlow<List<SpielZustand>>(emptyList())
    private val _spielUebersicht = MutableStateFlow<SpielUebersichtZustand?>(null)
    private val _rundenwechselAnzeige = MutableStateFlow<SpielZustand?>(null)
    private val _spielFehler = MutableSharedFlow<String>(extraBufferCapacity = 1)
    private val _aktionsMenueZustand = MutableStateFlow<AktionsMenueZustand?>(null)
    private val _aktionsMenueNavigation = MutableStateFlow<AktionsMenueNavigationZiel?>(null)
    private val _phasenPlan = MutableStateFlow<de.teutonstudio.zentralbank.fachlogik.planung.PhasenPlan?>(null)
    val phasenPlan = _phasenPlan.asStateFlow()
    private val _phasenRohstoffBestand = MutableStateFlow<de.teutonstudio.zentralbank.fachlogik.planung.PhasenRohstoffBestand?>(null)
    val phasenRohstoffBestand = _phasenRohstoffBestand.asStateFlow()
    private val _planVerlauf = MutableStateFlow<de.teutonstudio.zentralbank.fachlogik.planung.PlanVerlauf?>(null)
    val planVerlauf = _planVerlauf.asStateFlow()
    private val _planKonflikte = MutableStateFlow<List<de.teutonstudio.zentralbank.fachlogik.planung.PlanKonflikt>>(emptyList())
    val planKonflikte = _planKonflikte.asStateFlow()

    private val _eventArbeitsbereich = MutableStateFlow(SpielEventArbeitsbereich())
    private val _eventArbeitsbereichFehler = MutableStateFlow<String?>(null)
    private var aktionsMenueJob: Job? = null
    private var aktionsMenueGeneration = 0L
    private var aktionsMenueEintraege: Map<String, DomainAktionsEintrag> = emptyMap()
    private var aktionsMenueBewegungsZiele = emptyMap<String, de.teutonstudio.zentralbank.fachlogik.modell.KartenKante>()
    private var ausstehendeAktionsMenueAktion: String? = null
    private var spielAblauf: SpielSitzung? = null
    private var spielSeed: Long? = null
    private var botJob: Job? = null
    private val _botStatus = MutableStateFlow(de.teutonstudio.zentralbank.anwendung.BotStatus())
    val botStatus = _botStatus.asStateFlow()

    private fun botAnzeige(sitzung: SpielSitzung, aktiv: Boolean = false) {
        _botStatus.value = BotKoordinator(sitzung).status(aktiv)
    }

    fun botVertragOeffnen(id: HandelsAngebotId) {
        val sitzung = spielAblauf ?: return
        BotKoordinator(sitzung).vertragOeffnen(id)
        botAnzeige(sitzung)
        speichereAktuellenFachSpielstand()
    }

    fun botSpaeter(id: HandelsAngebotId, verfallen: Boolean) {
        val sitzung = spielAblauf ?: return
        BotKoordinator(sitzung).zurueckstellen(id, verfallen)
        botAnzeige(sitzung)
        speichereAktuellenFachSpielstand()
        starteBotSteuerung(sitzung)
    }

    private var verhandlung: Job? = null

    fun bauangeboteEinholen(ich: SpielerId, fehlende: Map<Rohstoff, Int>) =
        spielAblauf?.bauangeboteEinholen(ich, fehlende).orEmpty()

    fun botAngeboteEinholen(ich: SpielerId, ware: Rohstoff, menge: Int, kauf: Boolean) =
        spielAblauf?.botAngeboteEinholen(ich, ware, menge, kauf).orEmpty()

    fun botVerhandeln(aktion: SpielAktion, fertig: (BotHandelsergebnis?) -> Unit) {
        val sitzung = spielAblauf ?: return fertig(null)
        if (verhandlung?.isActive == true) return fertig(null)
        val revision = sitzung.revision
        val vorher = sitzung.zustand
        botJob?.cancel()
        verhandlung = scope.launch {
            val ergebnis = withContext(Dispatchers.Default) { sitzung.botHandel(aktion, revision) }
            if (sitzung !== spielAblauf) return@launch
            ergebnis.onSuccess {
                uebernehmeEreignisErgebnis(vorher, sitzung.vorschauZustand)
            }.onFailure { _spielFehler.tryEmit(it.message ?: "Vertrag nicht mehr verfügbar.") }
            botAnzeige(sitzung)
            fertig(ergebnis.getOrNull())
            starteBotSteuerung(sitzung)
        }
    }

    fun botPause(pausiert: Boolean) {
        val sitzung = spielAblauf ?: return
        BotKoordinator(sitzung).pause(pausiert)
        botAnzeige(sitzung)
        speichereAktuellenFachSpielstand()
        if (!pausiert) starteBotSteuerung(sitzung)
    }

    fun pausiertenZugBeenden(spieler: SpielerId, zugId: Long) {
        val sitzung = spielAblauf ?: return
        val vorher = sitzung.zustand
        val ergebnis = BotKoordinator(sitzung).pausiertenZugBeenden(spieler, zugId)
        botAnzeige(sitzung)
        if (_botStatus.value.handelsblatt != null) {
            speichereAktuellenFachSpielstand()
            return
        }
        if (uebernehmeAktion(vorher, ergebnis)) starteBotSteuerung(sitzung)
    }

    private fun starteBotSteuerung(sitzung: SpielSitzung) {
        botJob?.cancel()
        botJob = scope.launch {
            val bots = de.teutonstudio.zentralbank.anwendung.BotKoordinator(sitzung)
            sitzung.zustandsFluss.collect {
                while (spielAblauf === sitzung && _rundenwechselAnzeige.value == null) {
                    botAnzeige(sitzung, aktiv = true)
                    val vorher = sitzung.zustand
                    val fortgesetzt = withContext(Dispatchers.Default) { bots.schritt(interaktiv = true) }
                    botAnzeige(sitzung)
                    if (!fortgesetzt) { speichereAktuellenFachSpielstand(); break }
                    uebernehmeEreignisErgebnis(vorher, sitzung.vorschauZustand)
                    kotlinx.coroutines.delay(120)
                }
            }
        }
    }
    private var arbeitsbereiche: Map<String, SpielerArbeitsbereichDatensatz> = emptyMap()
    private var arbeitsbereichSpieler: String? = null

    val spielstaende: StateFlow<List<SpielstandUebersicht>> = _spielstaende.asStateFlow()
    val spielZustand: StateFlow<SpielZustand?> = _spielZustand.asStateFlow()
    val rundenZustaende: StateFlow<List<SpielZustand>> = _rundenZustaende.asStateFlow()
    val spielUebersicht: StateFlow<SpielUebersichtZustand?> = _spielUebersicht.asStateFlow()
    val rundenwechselAnzeige: StateFlow<SpielZustand?> = _rundenwechselAnzeige.asStateFlow()
    val spielFehler: SharedFlow<String> = _spielFehler.asSharedFlow()
    val aktionsMenueZustand: StateFlow<AktionsMenueZustand?> = _aktionsMenueZustand.asStateFlow()
    val aktionsMenueNavigation: StateFlow<AktionsMenueNavigationZiel?> = _aktionsMenueNavigation.asStateFlow()
    val eventArbeitsbereich: StateFlow<SpielEventArbeitsbereich> = _eventArbeitsbereich.asStateFlow()
    val eventArbeitsbereichFehler: StateFlow<String?> = _eventArbeitsbereichFehler.asStateFlow()

    lateinit var aktuelleDaten: Pair<SpielDaten,List<SpeicherDaten>>
    lateinit var aktuellesSpiel: Spiel
    val aktuellesSpielOderNull: Spiel?
        get() = if (::aktuellesSpiel.isInitialized) aktuellesSpiel else null

    /** Übergangsfassade: auch der lokale Pfad verwendet die Beobachtungs-basierte Spiel-UI. */
    fun spielUiSitzung(uiScope: CoroutineScope): SpielUiSitzung {
        val sitzung = requireNotNull(spielAblauf) { "Kein Spiel geladen." }
        val spieler = requireNotNull(sitzung.vorschauZustand.aktiverSpieler) { "Kein aktiver Spieler vorhanden." }
        return LokaleSpielUiSitzung(sitzung, spieler, uiScope, ::wendeAktionAn)
    }

    private fun setzeAktuellesSpiel(
        spiel: Spiel,
        daten: Pair<SpielDaten, List<SpeicherDaten>>,
        gespeichertesSpiel: GespeichertesSpiel? = null,
        neuesSpiel: Boolean = false,
        vorbereiteteSitzung: SpielSitzung? = null,
    ) {
        botJob?.cancel()
        aktuellesSpiel = spiel
        spielSeed = gespeichertesSpiel?.seed
        aktuelleDaten = daten
        arbeitsbereiche = gespeichertesSpiel?.arbeitsbereiche.orEmpty()
        val ablauf = vorbereiteteSitzung ?: gespeichertesSpiel?.let { gespeichert ->
            gespeichert.sitzung()
        } ?: SpielSitzung(spiel.zuSpielZustand().copy(
            dualzugRegelnAktiv = neuesSpiel,
            zonenwirtschaftAktiv = neuesSpiel,
            bankUndOffshoreRegelnAktiv = neuesSpiel,
            lagerwirtschaft = if (neuesSpiel) de.teutonstudio.zentralbank.fachlogik.modell.Lagerwirtschaft() else null,
        ).let { start ->
            if (!neuesSpiel) start else start.neuesRegelprofil().copy(
                geldpolitik = start.geldpolitik,
                rundeNullFreieWirtschaftseinheiten = start.rundeNullRestbestand.orEmpty()
                    .filterValues { bauteile -> bauteile.keys.none { it.art == BauteilArt.WIRTSCHAFTSREGION } }
                    .mapValues { SpielVorlagen.FREIE_WIRTSCHAFTSEINHEITEN },
            )
        })
        spielAblauf = ablauf
        _rundenwechselAnzeige.value = null
        arbeitsbereichSpieler = null
        _eventArbeitsbereich.value = SpielEventArbeitsbereich()
        _eventArbeitsbereichFehler.value = null
        aktualisiereSpielZustand(ablauf.vorschauZustand)
        starteProzugFallsNoetig()
        starteBotSteuerung(ablauf)
    }

    fun bankzinsen() = spielAblauf?.bankzinsen().orEmpty()
    fun bestaetigterProzug() = spielAblauf?.zustand?.zugStatus?.prozug

    fun aktionAnwenden(aktion: SpielAktion) = wendeAktionAn(aktion)

    fun erfasseMarktangebot(angebot: SpielAktion.HandelsangebotErstellen, gegenzeichnung: String?): Boolean {
        val sitzung = spielAblauf ?: return false
        if (!menschAmZug()) return false
        return uebernehmeAktion(sitzung.zustand, sitzung.marktangebotAnwenden(angebot, gegenzeichnung))
    }

    /**
     * Übergang für die noch ereignisbasierten Karten-Callbacks. Das von der Darstellung
     * beschriebene Vorhaben wird vor der Zustandsänderung in eine Spieleraktion übersetzt.
     */
    fun kartenEreignisAnwenden(ereignis: SpielEreignis) {
        runCatching { ereignis.alsSpielerAktion() }
            .onSuccess(::wendeAktionAn)
            .onFailure { fehler ->
                _spielFehler.tryEmit(
                    fehler.message ?: "Die Kartenaktion konnte nicht zugeordnet werden.",
                )
            }
    }

    fun meldeSpielFehler(meldung: String) {
        _spielFehler.tryEmit(meldung)
    }

    fun eventArbeitsbereichSpeichern(arbeitsbereich: SpielEventArbeitsbereich) {
        // Nach dem Abschluss gibt es keinen aktiven Sitz. Navigation bleibt rein lokal.
        if (spielAblauf?.zustand?.ergebnis != null) {
            _eventArbeitsbereich.value = arbeitsbereich.nurDatenseiten()
            return
        }
        val spieler = arbeitsbereichSpieler ?: return
        val vorher = arbeitsbereiche[spieler]
        val datensatz = SpielerArbeitsbereichDatensatz(
            revision = (vorher?.revision ?: 0L) + 1L,
            eventSchemaVersion = SPIEL_EVENT_SCHEMA_VERSION,
            inhalt = SpielEventArbeitsbereichCodec.kodieren(arbeitsbereich),
        )
        arbeitsbereiche = arbeitsbereiche + (spieler to datensatz)
        _eventArbeitsbereich.value = arbeitsbereich
        _eventArbeitsbereichFehler.value = null
        speichereAktuellenFachSpielstand()
    }

    fun eventArbeitsbereichZuruecksetzen() {
        val spieler = arbeitsbereichSpieler ?: return
        arbeitsbereiche = arbeitsbereiche - spieler
        _eventArbeitsbereich.value = SpielEventArbeitsbereich()
        _eventArbeitsbereichFehler.value = null
        arbeitsbereichMitPhaseAbgleichen(spielAblauf?.zustand)
        speichereAktuellenFachSpielstand()
    }

    fun passwortGeschuetzteSpieler(spielerNamen: Collection<String>): List<String> {
        val spielerNachName = spielAblauf?.vorschauZustand?.spieler.orEmpty().associateBy { it.name }
        return spielerNamen
            .distinct()
            .filter { name -> spielerNachName[name]?.let {
                it.steuerung == de.teutonstudio.zentralbank.fachlogik.modell.SpielerSteuerung.MENSCH && it.passwortHash.isNotBlank()
            } == true }
    }

    fun pruefeSpielerPasswoerter(passwoerter: Map<String, String>): Boolean {
        val spielerNachName = spielAblauf?.vorschauZustand?.spieler.orEmpty().associateBy { it.name }
        val gueltig = passwoerter.isNotEmpty() && passwoerter.all { (name, passwort) ->
            spielerNachName[name]?.pruefePasswort(passwort) == true
        }
        if (!gueltig) {
            _spielFehler.tryEmit("Die Willenserklärung wurde durch ein falsches Passwort abgelehnt.")
        }
        return gueltig
    }

    fun spielstandBeenden(nachBeenden: () -> Unit, beiFehler: () -> Unit) {
        botJob?.cancel()
        val speicherauftrag = aktuellerSpielstandSpeicherauftrag()
        if (speicherauftrag == null) {
            nachBeenden()
            return
        }
        scope.launch {
            try {
                speichereSpielstand(speicherauftrag)
                nachBeenden()
            } catch (throwable: Throwable) {
                beiFehler()
                _spielFehler.emit(
                    throwable.message ?: "Spielstand konnte nicht gespeichert werden.",
                )
            }
        }
    }

    fun baueMitAuslandseinkauf(
        bauEreignis: SpielEreignis,
        fehlendeRohstoffe: Map<Rohstoff, Int>,
    ): Boolean = baueBauplanMitAuslandseinkauf(listOf(listOf(bauEreignis)), fehlendeRohstoffe)

    fun baueBauplanMitAuslandseinkauf(
        bauEreignisse: List<List<SpielEreignis>>,
        fehlendeRohstoffe: Map<Rohstoff, Int>,
    ): Boolean {
        if (!menschAmZug()) return false
        if (bauEreignisse.isEmpty()) {
            _spielFehler.tryEmit("Der Plan enthält keine Vorhaben.")
            return false
        }
        val ausgangszustand = spielAblauf?.vorschauZustand ?: run {
            _spielFehler.tryEmit("Kein Spiel geladen.")
            return false
        }
        val importe = runCatching {
            de.teutonstudio.zentralbank.daten.zuordnung.bauimporte(ausgangszustand, fehlendeRohstoffe)
        }.getOrElse {
            _spielFehler.tryEmit(it.message ?: "Auslandseinkauf konnte nicht vorbereitet werden.")
            return false
        }
        // SpielSitzung rollt bei Ablehnung den kompletten Stapel einschließlich aller Importe zurück.
        return bauplanAnwenden(bauEreignisse, importe)
    }

    fun bauplanAnwenden(
        bauEreignisse: List<List<SpielEreignis>>,
        importe: List<SpielEreignis> = emptyList(),
    ): Boolean {
        if (!menschAmZug()) return false
        if (bauEreignisse.isEmpty()) {
            _spielFehler.tryEmit("Der Plan enthält keine Vorhaben.")
            return false
        }
        val ablauf = spielAblauf ?: run {
            _spielFehler.tryEmit("Kein Spiel geladen.")
            return false
        }
        val vorher = ablauf.zustand
        val (aktionen, einkauf) = runCatching {
            bauEreignisse.map { vorhaben -> vorhaben.map { it.alsSpielerAktion() } } to importe.map { it.alsSpielerAktion() }
        }
            .getOrElse { fehler ->
                _spielFehler.tryEmit(fehler.message ?: "Der Bauplan enthält keine Spieleraktion.")
                return false
            }
        val ergebnis = if (vorher.spielabschnitt == de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt.RUNDE_NULL) {
            ablauf.planungsAktionAnwenden(SpielAktion.StartaufstellungBestaetigen(requireNotNull(vorher.aktiverSpieler), aktionen.flatten()))
        } else ablauf.bauplanAnwenden(aktionen, einkauf)
        if (ergebnis.isFailure) {
            _spielFehler.tryEmit(
                ergebnis.exceptionOrNull()?.message ?: "Der Bauplan wurde fachlich abgelehnt."
            )
            return false
        }
        uebernehmeEreignisErgebnis(vorher, ablauf.vorschauZustand)
        return true
    }

    fun ereignisRueckgaengig() {
        if (!menschAmZug()) return
        val ablauf = spielAblauf
        if (ablauf == null) {
            _spielFehler.tryEmit("Kein Spiel geladen.")
            return
        }
        runCatching { ablauf.rueckgaengig() }
            .onSuccess { zustand ->
                aktualisiereSpielZustand(zustand)
                speichereAktuellenFachSpielstand()
            }
            .onFailure { fehler ->
                _spielFehler.tryEmit(fehler.message ?: "Es gibt nichts zum Rückgängigmachen.")
            }
    }

    fun ereignisWiederholen() {
        if (!menschAmZug()) return
        val ablauf = spielAblauf
        if (ablauf == null) {
            _spielFehler.tryEmit("Kein Spiel geladen.")
            return
        }
        ablauf.wiederholen()
            .onSuccess { zustand ->
                aktualisiereSpielZustand(zustand)
                speichereAktuellenFachSpielstand()
            }
            .onFailure { fehler ->
                _spielFehler.tryEmit(fehler.message ?: "Es gibt nichts zum Wiederholen.")
            }
    }

    fun prozugAbschliessen() {
        val zug = spielAblauf?.zustand?.zugStatus
        if (zug == null) {
            _spielFehler.tryEmit("Kein Zug aktiv.")
            return
        }
        wendeAktionAn(SpielAktion.ProzugAbschliessen(zug.zugId))
    }

    fun prozugVarianteAnwenden(schritte: List<SpielAktion.ProzugVariantenSchritt>) {
        val zugId = spielAblauf?.vorschauZustand?.zugStatus?.zugId ?: return
        wendeAktionAn(SpielAktion.ProzugVarianteAnwenden(zugId, schritte))
    }

    fun verarbeitungAusfuehren(feld: KartenFeld, laeufe: Int, zutat: Rohstoff? = null) {
        val zugId = spielAblauf?.vorschauZustand?.zugStatus?.zugId ?: return
        wendeAktionAn(SpielAktion.VerarbeitungAusfuehren(zugId, feld, laeufe, zutat))
    }

    fun verwaltungsstandortVersorgen(ecke: KartenEcke) {
        val zugId = spielAblauf?.vorschauZustand?.zugStatus?.zugId ?: return
        wendeAktionAn(SpielAktion.VerwaltungsstandortVersorgen(zugId, ecke))
    }

    fun verbindlichkeitBegleichen(verbindlichkeit: VerbindlichkeitId) {
        val zugId = spielAblauf?.vorschauZustand?.zugStatus?.zugId ?: return
        wendeAktionAn(SpielAktion.VerbindlichkeitBegleichen(zugId, verbindlichkeit))
    }

    fun beendeZug() {
        wendeAktionAn(SpielAktion.ZugBeenden)
    }

    fun planEintragAendern(id: String, ersatz: SpielAktion? = null) {
        if (!darfZugplanBearbeiten()) return
        val sitzung = spielAblauf ?: return
        val spieler = sitzung.zustand.aktiverSpieler ?: return
        sitzung.planEintragAendern(spieler, id, ersatz).fold(
            onSuccess = { aktualisiereSpielZustand(sitzung.vorschauZustand); speichereAktuellenFachSpielstand() },
            onFailure = { _spielFehler.tryEmit(it.message ?: "Plan konnte nicht geändert werden.") },
        )
    }

    fun planLegacyPreisAendern(id: String, preis: de.teutonstudio.zentralbank.fachlogik.modell.Geld) {
        if (!darfZugplanBearbeiten()) return
        val sitzung = spielAblauf ?: return
        val spieler = sitzung.zustand.aktiverSpieler ?: return
        sitzung.planLegacyPreisAendern(spieler, id, preis).fold(
            onSuccess = { aktualisiereSpielZustand(sitzung.vorschauZustand); speichereAktuellenFachSpielstand() },
            onFailure = { _spielFehler.tryEmit(it.message ?: "Plan konnte nicht geändert werden.") },
        )
    }

    fun bereichAendern(auftrag: de.teutonstudio.zentralbank.fachlogik.planung.Bereichsauftrag) {
        if (!darfZugplanBearbeiten()) return
        val sitzung = spielAblauf ?: return
        val aktiv = sitzung.zustand.aktiverSpieler ?: return
        val spieler = if (auftrag.art == de.teutonstudio.zentralbank.fachlogik.planung.Bereichsauftrag.Art.GEGENZEICHNEN)
            sitzung.planFuer(aktiv)?.rueckabwicklungen?.singleOrNull { it.schritt in auftrag.schritte }?.gegenpartei ?: return
        else aktiv
        sitzung.bereichAendern(spieler, auftrag).fold(
            onSuccess = { aktualisiereSpielZustand(sitzung.vorschauZustand); speichereAktuellenFachSpielstand() },
            onFailure = { _spielFehler.tryEmit(it.message ?: "Bereich konnte nicht geändert werden.") },
        )
    }

    fun planZuruecksetzen() {
        if (!darfZugplanBearbeiten()) return
        val sitzung = spielAblauf ?: return
        val spieler = sitzung.zustand.aktiverSpieler ?: return
        sitzung.planZuruecksetzen(spieler).onSuccess {
            aktualisiereSpielZustand(sitzung.vorschauZustand)
            speichereAktuellenFachSpielstand()
        }
    }

    suspend fun planAlternativen(id: String): List<SpielAktion> {
        val sitzung = spielAblauf ?: return emptyList()
        val spieler = sitzung.zustand.aktiverSpieler ?: return emptyList()
        return withContext(Dispatchers.Default) { sitzung.planAlternativen(spieler, id) }
    }

    private fun darfZugplanBearbeiten(): Boolean =
        spielAblauf?.let { BotKoordinator(it).status().manuellerZug } != null || menschAmZug()

    private fun menschAmZug(): Boolean {
        val s = spielAblauf?.zustand ?: return false
        if (s.spieler.find { it.id == s.aktiverSpieler }?.steuerung == de.teutonstudio.zentralbank.fachlogik.modell.SpielerSteuerung.BOT) {
            _spielFehler.tryEmit("Der Bot entscheidet selbst über seinen Zug.")
            return false
        }
        return true
    }

    private fun wendeAktionAn(aktion: SpielAktion): Boolean = wendeAktionAn(aktion, emptyMap())

    private fun wendeAktionAn(aktion: SpielAktion, zeichnungen: Map<String, String>): Boolean {
        val antwortender = when (aktion) {
            is SpielAktion.HandelsangebotAnnehmen -> aktion.spieler
            is SpielAktion.HandelsangebotAblehnen -> aktion.spieler
            is SpielAktion.AnleihenangebotAnnehmen -> aktion.spieler
            is SpielAktion.AnleihenangebotAblehnen -> aktion.spieler
            is SpielAktion.WaffenstillstandAnnehmen -> aktion.spieler
            is SpielAktion.WaffenstillstandAblehnen -> aktion.spieler
            is SpielAktion.WaffenstillstandZurueckziehen -> aktion.spieler
            is SpielAktion.KriegsurkundeBeantworten -> aktion.spieler
            is SpielAktion.FriedensvertragAnnehmen -> aktion.spieler
            else -> null
        }
        if (antwortender != null) {
            val sitzung = spielAblauf ?: return false
            if (sitzung.zustand.spieler.find { it.id == antwortender }?.steuerung != de.teutonstudio.zentralbank.fachlogik.modell.SpielerSteuerung.MENSCH) return false
            if (sitzung.zustand.aktiverSpieler != antwortender) {
                val vorher = sitzung.zustand
                val ergebnis = if (aktion is SpielAktion.KriegsurkundeBeantworten)
                    sitzung.planungsAktionAnwenden(aktion) else sitzung.aktionAnwenden(aktion)
                return ergebnis.fold(
                    onSuccess = {
                        uebernehmeEreignisErgebnis(vorher, sitzung.vorschauZustand)
                        if (sitzung.botFortschritt.wartetAufMenschen) botPause(false)
                        true
                    },
                    onFailure = { _spielFehler.tryEmit(it.message ?: "Die Antwort ist nicht mehr ausführbar."); false },
                )
            }
        }
        val versorgung = aktion is SpielAktion.MitAuslandHandeln ||
            aktion is SpielAktion.LagerAktion.UeberschussBehandeln || aktion is SpielAktion.LagerAktion.Verlagern
        if (versorgung) {
            if (!darfZugplanBearbeiten()) return false
        } else if (!menschAmZug()) return false
        val sitzung = spielAblauf
        if (sitzung == null) {
            _spielFehler.tryEmit("Kein Spiel geladen.")
            return false
        }
        val vorher = sitzung.zustand
        val vorschau = sitzung.vorschauZustand
        fun istBot(id: SpielerId) = vorher.spieler.find { it.id == id }?.steuerung == de.teutonstudio.zentralbank.fachlogik.modell.SpielerSteuerung.BOT
        val absicht = if (aktion is SpielAktion.RohstoffHandeln && (vorher.mk3 || istBot(aktion.kaeufer) || istBot(aktion.verkaeufer))) {
            val mensch = vorher.aktiverSpieler ?: return false
            if (mensch != aktion.kaeufer && mensch != aktion.verkaeufer) return false
            val kauft = mensch == aktion.kaeufer
            SpielAktion.HandelsangebotErstellen(mensch, if (kauft) aktion.verkaeufer else aktion.kaeufer,
                angeboteneRohstoffe = if (kauft) emptyMap() else mapOf(aktion.rohstoff to aktion.menge),
                geforderteRohstoffe = if (kauft) mapOf(aktion.rohstoff to aktion.menge) else emptyMap(),
                angebotenerGeldbetrag = if (kauft) aktion.preis else Geld.NULL,
                geforderterGeldbetrag = if (kauft) Geld.NULL else aktion.preis)
        } else aktion
        // Bot-Käufer prüft die Sitzung erneut am aktuellen Zugplan.
        if (aktion is SpielAktion.AnleiheEmittieren && istBot(aktion.spieler) ||
            aktion is SpielAktion.AnleiheAufstocken && (istBot(aktion.spieler) ||
                (de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung.besitzer(vorschau, aktion.alteAnleihe) as? KontoId.Spieler)?.id?.let(::istBot) == true)) {
            _spielFehler.tryEmit("Eine freiwillige Bot-Finanzierung benötigt eine eigene Bot-Entscheidung.")
            return false
        }
        val ergebnis = if (vorher.mk3 && aktion is SpielAktion.RohstoffHandeln &&
            absicht is SpielAktion.HandelsangebotErstellen && !istBot(aktion.kaeufer) && !istBot(aktion.verkaeufer)) {
            fun zeichen(id: SpielerId?) = zeichnungen[vorher.spieler.firstOrNull { it.id == id }?.name].orEmpty()
            sitzung.lokalerVertrag(absicht.copy(kuerzel = zeichen(absicht.spieler)), zeichen(absicht.empfaenger))
        } else sitzung.planungsAktionAnwenden(absicht)
        return uebernehmeAktion(vorher, ergebnis)
    }

    private fun uebernehmeAktion(vorher: SpielZustand, ergebnis: Result<SpielSchrittErgebnis>): Boolean {
        return ergebnis.fold(
            onSuccess = { ergebnis ->
                uebernehmeEreignisErgebnis(vorher, ergebnis.zustand)
                true
            },
            onFailure = { fehler ->
                _spielFehler.tryEmit(fehler.message ?: "Spielaktion wurde abgelehnt.")
                false
            },
        )
    }

    private fun uebernehmeEreignisErgebnis(vorher: SpielZustand, nachher: SpielZustand) {
        if ((spielAblauf?.zustand?.rundenzähler ?: nachher.rundenzähler) > vorher.rundenzähler) {
            aktualisiereSpielZustand(nachher)
            _rundenwechselAnzeige.value = nachher
        } else {
            aktualisiereSpielZustand(nachher)
            starteProzugFallsNoetig()
        }
        speichereAktuellenFachSpielstand()
    }

    private fun starteProzugFallsNoetig() {
        if (_rundenwechselAnzeige.value != null) return
        val ablauf = spielAblauf ?: return
        val zug = ablauf.vorschauZustand.zugStatus?.takeIf { es ->
            ablauf.zustand.zugStatus?.let { it.zugId == es.zugId && it.phase == es.phase } == true
        } ?: return
        if (ablauf.zustand.spielabschnitt != de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt.REGULAER ||
            zug.phase != ZugPhase.Prozug || zug.prozug.begonnen
        ) return
        ablauf.planungsAktionAnwenden(SpielAktion.ProzugBeginnen(zug.zugId))
            .onSuccess { ergebnis ->
                aktualisiereSpielZustand(ergebnis.zustand)
                speichereAktuellenFachSpielstand()
            }
            .onFailure { fehler ->
                _spielFehler.tryEmit(fehler.message ?: "Prozug konnte nicht begonnen werden.")
            }
    }

    fun rundenwechselAngezeigt() {
        val animationWarAktiv = _rundenwechselAnzeige.value != null
        _rundenwechselAnzeige.value = null
        if (animationWarAktiv) {
            starteProzugFallsNoetig()
            spielAblauf?.let(::starteBotSteuerung)
        }
    }

    fun aktualisiereWarenkorb(neuerWarenkorb: Map<Rohstoffe, Int>) {
        if (neuerWarenkorb.values.any { it < 0 }) {
            _spielFehler.tryEmit("Warenkorbmengen dürfen nicht negativ sein.")
            return
        }
        wendeAktionAn(SpielAktion.WarenkorbAendern(neuerWarenkorb.filterValues { it > 0 }
            .mapKeys { (rohstoff, _) -> rohstoff.zuRohstoff() }))
    }

    fun erfasseRohstoffhandel(handel: RohstoffHandel, zeichnungen: Map<String, String> = emptyMap()): Boolean {
        val fachEreignis = runCatching { handel.zuFachEreignis() }.getOrElse { fehler ->
            _spielFehler.tryEmit(fehler.message ?: "Handel kann nicht zugeordnet werden.")
            return false
        }
        if (zeichnungen.isNotEmpty() && fachEreignis is SpielEreignis.RohstoffHandel) {
            return wendeAktionAn(SpielAktion.RohstoffHandeln(fachEreignis.kaeufer, fachEreignis.verkaeufer,
                fachEreignis.rohstoff, fachEreignis.menge, fachEreignis.preis), zeichnungen)
        }
        return erfasseHandel(
            handel = handel,
            fachEreignis = fachEreignis,
            speicherdatum = {
                HandelsDaten(
                    aktuelleRundenDaten(),
                    handel,
                ).copy(spielID = aktuelleDaten.first.spielID)
            },
            speichern = tabellenSpeicher::insertHandel,
            fehlermeldung = "Handel konnte nicht gespeichert werden.",
        )
    }

    fun emittiereAnleihe(handel: Anleihenhandel): Boolean {
        val fachEreignis = runCatching { handel.zuEmissionsEreignis() }.getOrElse { fehler ->
            _spielFehler.tryEmit(fehler.message ?: "Anleihe kann nicht zugeordnet werden.")
            return false
        }
        return erfasseHandel(
            handel = handel,
            fachEreignis = fachEreignis,
            speicherdatum = {
                AnleiheDaten(
                    aktuelleRundenDaten(),
                    mapOf((aktuellesSpiel.aktuelleRunde - 1) to handel),
                ).copy(spielID = aktuelleDaten.first.spielID)
            },
            speichern = tabellenSpeicher::insertAnleihe,
            fehlermeldung = "Anleihe konnte nicht gespeichert werden.",
        )
    }

    fun anleiheUebertragen(ereignis: SpielEreignis): Boolean {
        val stand = spielAblauf?.vorschauZustand ?: return false
        if (stand.spielabschnitt != de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt.REGULAER) return false
        when (ereignis) {
            is SpielEreignis.AnleiheVerkauft ->
                if (ereignis.verkaeufer != stand.aktiverSpieler || ereignis.unterschriften == null) return false
            is SpielEreignis.AnleiheFreiwilligZurueckgekauft ->
                if (ereignis.emittent != stand.aktiverSpieler || ereignis.unterschriften == null) return false
            else -> return false
        }
        return fachhandelPlanen(ereignis)
    }

    private fun fachhandelPlanen(fachEreignis: SpielEreignis): Boolean {
        val aktion = when (fachEreignis) {
            is SpielEreignis.AuslandsHandel -> fachEreignis.alsSpielerAktion()
            is SpielEreignis.RohstoffHandel -> SpielAktion.RohstoffHandeln(fachEreignis.kaeufer, fachEreignis.verkaeufer, fachEreignis.rohstoff, fachEreignis.menge, fachEreignis.preis)
            is SpielEreignis.AnleiheEmittiert -> SpielAktion.AnleiheEmittieren(fachEreignis.anleihe.emittent, fachEreignis.anleihe.nennwert, fachEreignis.anleihe.zinsBasispunkte, fachEreignis.anleihe.laufzeitRunden, fachEreignis.anleihe.zinsbetrag, fachEreignis.erwerber, fachEreignis.erloes,
                fachEreignis.unterschriften?.let { AnleiheZeichnung(fachEreignis.anleihe.emittentenZeichen, it) })
            is SpielEreignis.AnleiheFreiwilligZurueckgekauft -> SpielAktion.AnleiheFreiwilligZurueckkaufen(fachEreignis.emittent, fachEreignis.anleihe, fachEreignis.preis, fachEreignis.unterschriften)
            else -> null
        }
        if (aktion != null) return wendeAktionAn(aktion)
        val sitzung = spielAblauf ?: return false
        val botIds = sitzung.zustand.spieler.filter { it.steuerung == de.teutonstudio.zentralbank.fachlogik.modell.SpielerSteuerung.BOT }.map { it.id }.toSet()
        val betrifftBot = when (fachEreignis) {
            is SpielEreignis.AnleiheGekauft -> fachEreignis.kaeufer in botIds || (fachEreignis.verkaeufer as? KontoId.Spieler)?.id in botIds
            is SpielEreignis.AnleiheVerkauft -> fachEreignis.verkaeufer in botIds
            else -> false
        }
        if (betrifftBot || !menschAmZug()) {
            _spielFehler.tryEmit("Für dieses Geschäft ist eine eigene Bot-Zustimmung erforderlich.")
            return false
        }
        return sitzung.legacyEreignisPlanen(fachEreignis).fold(
            onSuccess = { aktualisiereSpielZustand(it.zustand); speichereAktuellenFachSpielstand(); true },
            onFailure = { _spielFehler.tryEmit(it.message ?: "Geschäft konnte nicht geplant werden."); false },
        )
    }

    fun erfasseAnleihenhandel(handel: Anleihenhandel): Boolean {
        val bestehendeAnleihe = aktuellesSpiel.anleihen
            .firstOrNull { anzeige -> anzeige.anleihe === handel.anleihe }
            ?: return emittiereAnleihe(handel)
        val bisherigesDatum = aktuelleDaten.second
            .filterIsInstance<AnleiheDaten>()
            .firstOrNull { daten -> daten.passtZu(bestehendeAnleihe) }

        val fachEreignis = runCatching {
            handel.zuAnleihenHandelsEreignis(bestehendeAnleihe)
        }.getOrElse { fehler ->
            _spielFehler.tryEmit(fehler.message ?: "Anleihehandel kann nicht zugeordnet werden.")
            return false
        }
        if (spielAblauf?.zustand?.spielabschnitt == de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt.REGULAER) {
            return fachhandelPlanen(fachEreignis)
        }
        if (!pruefeFachEreignis(fachEreignis)) return false

        val neueAnzeige = try {
            aktuellesSpiel.fuegeHandelZurAktuellenRundeHinzu(handel)
            aktuellesSpiel.anleihen.first { anzeige -> anzeige.anleihe === handel.anleihe }
        } catch (throwable: Throwable) {
            _spielFehler.tryEmit(
                throwable.message ?: "Anleihehandel konnte nicht gespeichert werden."
            )
            return false
        }

        val aktualisiertesDatum = (bisherigesDatum ?: AnleiheDaten(
            aktuelleRundenDaten().copy(index = bestehendeAnleihe.emittiert),
            bestehendeAnleihe.handelsverlauf,
        ).copy(spielID = aktuelleDaten.first.spielID)).copy(
            handel = neueAnzeige.speichereHandelsverlauf(),
        )
        val spielDaten = aktuelleDaten.first
        val neueDatenListe = if (bisherigesDatum == null) {
            aktuelleDaten.second + aktualisiertesDatum
        } else {
            aktuelleDaten.second.map { daten ->
                if (daten === bisherigesDatum) aktualisiertesDatum else daten
            }
        }
        aktuelleDaten = spielDaten to neueDatenListe
        if (!uebernehmeFachEreignis(fachEreignis)) return false

        if (spielDaten.spielID == (-1).toLong()) return true

        _spielDatenListe.update { spiele ->
            spiele + (spielDaten to neueDatenListe)
        }
        scope.launch(Dispatchers.IO) {
            try {
                datenbankBereit.await()
                tabellenSpeicher.updateAnleiheHandel(aktualisiertesDatum)
            } catch (throwable: Throwable) {
                _spielFehler.tryEmit(
                    throwable.message ?: "Anleihehandel konnte nicht gespeichert werden."
                )
            }
        }
        return true
    }

    private fun RohstoffHandel.zuFachEreignis(): SpielEreignis {
        val verkaeufer = besitzer
        val kaeufer = erwerber
        return when {
            verkaeufer == Ausland -> SpielEreignis.AuslandsHandel(
                mengenpreis = true,
                spieler = kaeufer.zuSpielerId(),
                rohstoff = rohstoff.zuRohstoff(),
                menge = anzahl,
                preis = betrag.zuGeld(),
                art = AussenhandelsArt.IMPORT,
            )
            kaeufer == Ausland -> SpielEreignis.AuslandsHandel(
                mengenpreis = true,
                spieler = verkaeufer.zuSpielerId(),
                rohstoff = rohstoff.zuRohstoff(),
                menge = anzahl,
                preis = betrag.zuGeld(),
                art = AussenhandelsArt.EXPORT,
            )
            else -> SpielEreignis.RohstoffHandel(
                kaeufer = kaeufer.zuSpielerId(),
                verkaeufer = verkaeufer.zuSpielerId(),
                rohstoff = rohstoff.zuRohstoff(),
                menge = anzahl,
                preis = betrag.zuGeld(),
            )
        }
    }

    private fun Anleihenhandel.zuEmissionsEreignis(): SpielEreignis.AnleiheEmittiert {
        val runde = requireNotNull(spielAblauf?.vorschauZustand) {
            "Kein autoritativer Spielzustand geladen."
        }.rundenzähler
        val emittent = anleihe.schuldiger.zuSpielerId()
        val id = AnleiheId(
            listOf(
                runde,
                anleihe.schuldiger.name,
                anleihe.sondervermögen.speichereString(),
                anleihe.unvermögen.speichereString(),
                anleihe.laufzeit,
            ).joinToString("#"),
        )
        return SpielEreignis.AnleiheEmittiert(
            anleihe = de.teutonstudio.zentralbank.fachlogik.modell.Anleihe(
                id = id,
                emittent = emittent,
                nennwert = anleihe.sondervermögen.zuGeld(),
                zinsBasispunkte = anleihe.erhalteZinssatz() * 100,
                laufzeitRunden = anleihe.laufzeit,
                zinsbetrag = anleihe.unvermögen.zuGeld(),
                emissionsRunde = runde,
                faelligkeitsRunde = anleihe.faelligkeitsrunde(runde),
                emittentenZeichen = emittentenZeichen,
            ),
            erwerber = erwerber.zuKontoId(),
            erloes = preis.zuGeld(),
            mitStandortbonus = erwerber == Geschäftsbank,
            unterschriften = unterschriften,
        )
    }

    private fun Anleihenhandel.zuAnleihenHandelsEreignis(
        anzeige: AnleiheAnzeige,
    ): SpielEreignis {
        val id = AnleiheId(
            listOf(
                anzeige.emittiert,
                anzeige.schuldiger.name,
                anzeige.sondervermoegen.speichereString(),
                anzeige.unvermoegen.speichereString(),
                anzeige.laufzeit,
            ).joinToString("#"),
        )
        return if (erwerber.name == anzeige.schuldiger.name) {
            SpielEreignis.AnleiheFreiwilligZurueckgekauft(
                anleihe = id,
                emittent = anzeige.schuldiger.zuSpielerId(),
                preis = preis.zuGeld(), unterschriften = unterschriften,
            )
        } else {
            when (val kaeufer = erwerber.zuKontoId()) {
                is KontoId.Spieler -> SpielEreignis.AnleiheGekauft(
                    anleihe = id,
                    kaeufer = kaeufer.id,
                    verkaeufer = besitzer.zuKontoId(),
                    preis = preis.zuGeld(), unterschriften = unterschriften,
                )
                KontoId.Bank -> SpielEreignis.AnleiheVerkauft(
                    anleihe = id,
                    verkaeufer = besitzer.zuSpielerId(),
                    kaeufer = KontoId.Bank, mitStandortbonus = true,
                    preis = preis.zuGeld(), unterschriften = unterschriften,
                )
                KontoId.Ausland -> error("Das Ausland handelt keine Anleihen.")
            }
        }
    }

    private fun JuristischePerson.zuSpielerId(): SpielerId {
        val zustand = requireNotNull(spielAblauf?.vorschauZustand) { "Kein Spiel geladen." }
        return zustand.spieler.firstOrNull { spieler -> spieler.name == name }?.id
            ?: error("Unbekannter Spieler: $name")
    }

    private fun JuristischePerson.zuKontoId(): KontoId = when (this) {
        Geschäftsbank -> KontoId.Bank
        Ausland -> KontoId.Ausland
        else -> KontoId.Spieler(zuSpielerId())
    }

    private fun aktuelleRundenDaten(): RundeDaten {
        val runde = (aktuellesSpiel.aktuelleRunde - 1).coerceAtLeast(0)
        return RundeDaten(
            index = runde,
            zinsatz = aktuellesSpiel.leitzinssatz(runde) ?: 0f,
        )
    }

    private fun <T : SpeicherDaten> erfasseHandel(
        handel: Handel,
        fachEreignis: SpielEreignis,
        speicherdatum: () -> T,
        speichern: suspend (T) -> Long,
        fehlermeldung: String,
    ): Boolean {
        if (spielAblauf?.zustand?.spielabschnitt == de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt.REGULAER) {
            return fachhandelPlanen(fachEreignis)
        }
        if (!pruefeFachEreignis(fachEreignis)) return false
        val datum = try {
            aktuellesSpiel.fuegeHandelZurAktuellenRundeHinzu(handel)
            speicherdatum()
        } catch (throwable: Throwable) {
            _spielFehler.tryEmit(throwable.message ?: fehlermeldung)
            return false
        }

        val spielDaten = aktuelleDaten.first
        val neueDatenListe = aktuelleDaten.second + datum
        aktuelleDaten = spielDaten to neueDatenListe

        if (!uebernehmeFachEreignis(fachEreignis)) return false

        if (spielDaten.spielID == (-1).toLong()) return true

        _spielDatenListe.update { spiele ->
            spiele + (spielDaten to neueDatenListe)
        }

        scope.launch(Dispatchers.IO) {
            try {
                datenbankBereit.await()
                speichern(datum)
            } catch (throwable: Throwable) {
                _spielFehler.tryEmit(throwable.message ?: fehlermeldung)
            }
        }
        return true
    }

    private fun pruefeFachEreignis(ereignis: SpielEreignis): Boolean {
        val zustand = spielAblauf?.vorschauZustand ?: return false
        return SpielSitzung(zustand).ereignisAnwenden(ereignis).fold(
            onSuccess = { true },
            onFailure = { fehler ->
                _spielFehler.tryEmit(fehler.message ?: "Handel wurde fachlich abgelehnt.")
                false
            },
        )
    }

    private fun uebernehmeFachEreignis(ereignis: SpielEreignis): Boolean {
        val ablauf = spielAblauf ?: return false
        return ablauf.ereignisAnwenden(ereignis).fold(
            onSuccess = { zustand ->
                aktualisiereSpielZustand(zustand)
                speichereAktuellenFachSpielstand()
                true
            },
            onFailure = { fehler ->
                _spielFehler.tryEmit(fehler.message ?: "Handel wurde fachlich abgelehnt.")
                false
            },
        )
    }

    private fun aktualisiereSpielZustand(zustand: SpielZustand) {
        val spieler = spielAblauf?.zustand?.aktiverSpieler
        aktuellesSpielOderNull?.aktualisiereWarenkorb(zustand.warenkorb.mapKeys { (rohstoff, _) -> rohstoff.zuRohstoffe() })
        _phasenPlan.value = spieler?.let { spielAblauf?.planFuer(it) }
        _phasenRohstoffBestand.value = spieler?.let { spielAblauf?.phasenRohstoffBestand(it) }
        val auswertung = spieler?.let { spielAblauf?.planAuswertung(it) }
        _planKonflikte.value = auswertung?.konflikte.orEmpty()
        _planVerlauf.value = auswertung?.verlauf
        val verbindlich = spielAblauf?.zustand ?: zustand
        gleicheLegacyRundenAn(verbindlich)
        aktuellesSpielOderNull?.aktualisiereAktivenSpieler(verbindlich.zugStatus?.spieler?.wert)
        _spielZustand.value = zustand
        _rundenZustaende.value = spielAblauf?.rundenZustaende().orEmpty()
        _spielUebersicht.value = zustand.zuSpielUebersichtZustand()
        arbeitsbereichMitPhaseAbgleichen(verbindlich)
        if (_aktionsMenueZustand.value != null) {
            aktionsMenueOeffnen()
        }
    }

    /**
     * Die alte Android-Darstellung führt parallele Rundentabellen. Der Spielkern ist
     * autoritativ; deshalb werden fehlende reine Darstellungsrunden hier nachgezogen,
     * bevor Handel oder Anleihen in die laufende Runde geschrieben werden.
     */
    private fun gleicheLegacyRundenAn(zustand: SpielZustand) {
        val spiel = aktuellesSpielOderNull ?: return
        if (!::aktuelleDaten.isInitialized) return
        val neueRunden = mutableListOf<RundeDaten>()
        while (spiel.aktuelleRunde - 1 < zustand.rundenzähler) {
            spiel.beginneNaechsteRunde(
                zustand.leitzins.wert.toFloat() /
                    de.teutonstudio.zentralbank.fachlogik.modell.Basispunkte.BASISPUNKTE_PRO_PROZENT,
            )
            neueRunden += RundeDaten(
                index = spiel.aktuelleRunde - 1,
                zinsatz = spiel.aktuellerLeitzinssatz,
            ).copy(spielID = aktuelleDaten.first.spielID)
        }
        if (neueRunden.isEmpty()) return

        val spielDaten = aktuelleDaten.first
        aktuelleDaten = spielDaten to (aktuelleDaten.second + neueRunden)
        if (spielDaten.spielID == -1L) return

        _spielDatenListe.update { spiele ->
            (spiele - spielDaten) + (spielDaten to aktuelleDaten.second)
        }
        scope.launch(Dispatchers.IO) {
            try {
                datenbankBereit.await()
                neueRunden.forEach { runde -> tabellenSpeicher.insertRunde(runde) }
            } catch (throwable: Throwable) {
                _spielFehler.tryEmit(
                    throwable.message ?: "Rundendaten konnten nicht synchronisiert werden.",
                )
            }
        }
    }

    private fun arbeitsbereichMitPhaseAbgleichen(zustand: SpielZustand?) {
        val spieler = zustand?.aktiverSpieler?.wert
        var basis = _eventArbeitsbereich.value
        if (spieler != arbeitsbereichSpieler) {
            arbeitsbereichSpieler = spieler
            val datensatz = spieler?.let(arbeitsbereiche::get)
            basis = if (datensatz == null) {
                _eventArbeitsbereichFehler.value = null
                SpielEventArbeitsbereich()
            } else {
                _eventArbeitsbereichFehler.value = null
                SpielEventArbeitsbereichCodec.dekodieren(datensatz.eventSchemaVersion, datensatz.inhalt)
                    .onFailure {
                        _eventArbeitsbereichFehler.value =
                            "Der Arbeitsbereich von $spieler konnte nicht wiederhergestellt werden."
                    }
                    .getOrDefault(SpielEventArbeitsbereich())
            }
        }
        val zug = zustand?.zugStatus
        val istRegulaer = zustand?.spielabschnitt ==
            de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt.REGULAER
        val phasenZugId: Long? = if (istRegulaer) zug?.zugId else null
        val phasenName: String? = if (istRegulaer) zug?.phase?.toString() else null
        val abgeglichen = SpielEventReducer.phaseAbgleichen(
            arbeitsbereich = basis,
            zugId = phasenZugId,
            phase = phasenName,
        )
        _eventArbeitsbereich.value = abgeglichen
        if (spieler != null && abgeglichen != basis) {
            val vorher = arbeitsbereiche[spieler]
            arbeitsbereiche = arbeitsbereiche + (
                spieler to SpielerArbeitsbereichDatensatz(
                    revision = (vorher?.revision ?: 0L) + 1L,
                    eventSchemaVersion = SPIEL_EVENT_SCHEMA_VERSION,
                    inhalt = SpielEventArbeitsbereichCodec.kodieren(abgeglichen),
                )
            )
        }
    }

    private fun SpielEreignis.alsSpielerAktion(): SpielAktion = when (this) {
        is SpielEreignis.AuslandsHandel -> SpielAktion.MitAuslandHandeln(
            spieler,
            rohstoff,
            menge,
            preis,
            art,
        )
        is SpielEreignis.HauptbahnhofPlatziert ->
            SpielAktion.HauptbahnhofPlatzieren(spieler, ecke)
        is SpielEreignis.FrachtschiffGebaut -> SpielAktion.FrachtschiffBauen(spieler, hafen)
        is SpielEreignis.EckGebaeudeGebaut -> SpielAktion.EckGebaeudeBauen(spieler, ecke, typ, seeanschluss)
        is SpielEreignis.VerwaltungsruineRepariert -> SpielAktion.VerwaltungsruineReparieren(spieler, ecke)
        is SpielEreignis.EckGebaeudeAufgewertet ->
            SpielAktion.EckGebaeudeAufwerten(spieler, ecke, zu)
        is SpielEreignis.SchieneGebaut -> SpielAktion.SchieneBauen(spieler, kante)
        is SpielEreignis.OffshoreAusgefuehrt -> aktion
        is SpielEreignis.NeutraleAnlageErrichtet ->
            SpielAktion.AnlageErrichten(errichter, feld, anlage)
        is SpielEreignis.KartenBelegungEntfernt ->
            SpielAktion.BelegungAbreissen(spieler, ort)
        is SpielEreignis.SeewegEingerichtet ->
            SpielAktion.SeewegEinrichten(spieler, hafenA, hafenB, richtung, id.takeIf { spielAblauf?.zustand?.mk3 == true })
        is SpielEreignis.SeewegEntfernt -> SpielAktion.SeewegEntfernen(spieler, id)
        is SpielEreignis.KriegsEinheitGebaut ->
            SpielAktion.KriegsEinheitBauen(spieler, typ, kante)
        is SpielEreignis.KriegsEinheitEingesetzt ->
            SpielAktion.KriegsEinheitEinsetzen(spieler, gegner, typ, ort)
        is SpielEreignis.KriegsEinheitBewegt -> SpielAktion.KriegsEinheitBewegen(spieler, id, weg.last())
        is SpielEreignis.KriegsEinheitenBewegt -> SpielAktion.KriegsEinheitenBewegen(spieler, ids, weg.last())
        else -> error(
            "${this::class.simpleName} ist keine direkt auswählbare Bau- oder Handelsaktion.",
        )
    }

    private data class SpielstandSpeicherauftrag(
        val spielId: Long,
        val aenderungsNummer: Long,
        val spielstand: GespeichertesSpiel,
        val uebersicht: SpielstandUebersicht,
    )

    private fun aktuellerSpielstandSpeicherauftrag(): SpielstandSpeicherauftrag? {
        val ablauf = spielAblauf ?: return null
        val spielId = aktuelleDaten.first.spielID
        if (spielId < 0) return null
        return synchronized(ablauf) {
            // Übersicht und persistierte Ereignisse stammen aus derselben Revision.
            // Der autoritative Zustand liegt bereits vor; kein Replay nach dem IO-Aufruf.
            val sicherung = ablauf.sicherungsSnapshot(spielId, arbeitsbereiche)
            val nummer = naechsteAblageAenderung.incrementAndGet()
            ablageReihenfolge.vormerken(spielId, nummer)
            SpielstandSpeicherauftrag(
                spielId = spielId,
                aenderungsNummer = nummer,
                spielstand = sicherung.spielstand.copy(seed = spielSeed),
                uebersicht = sicherung.uebersicht,
            )
        }
    }

    private suspend fun speichereSpielstand(auftrag: SpielstandSpeicherauftrag, zwischenstand: Boolean = false) {
        datenbankBereit.await()
        val gespeichert = withContext(Dispatchers.IO) {
            ablageAendern(auftrag.spielId, auftrag.aenderungsNummer, zwischenstand) {
                spielSpeichern(auftrag.spielstand)
            }
        }
        if (gespeichert) {
            val uebersicht = auftrag.uebersicht
            _spielstaende.update { spielstaende ->
                listOf(testSpielstandUebersicht) +
                    (spielstaende.filter { spielstand ->
                        spielstand.id >= 0 && spielstand.id != auftrag.spielId
                    } + uebersicht).sortedBy(SpielstandUebersicht::id)
            }
        }
    }

    private fun speichereAktuellenFachSpielstand() {
        val speicherauftrag = aktuellerSpielstandSpeicherauftrag() ?: return
        scope.launch {
            try {
                speichereSpielstand(speicherauftrag, zwischenstand = true)
            } catch (throwable: Throwable) {
                _spielFehler.tryEmit(
                    throwable.message ?: "Spielstand konnte nicht gespeichert werden.",
                )
            }
        }
    }

    private suspend fun ablageAendern(
        spielId: Long,
        aenderungsNummer: Long,
        zwischenstand: Boolean = false,
        aenderung: suspend SpielAblage.() -> Unit,
    ): Boolean = ablageReihenfolge.ausfuehren(spielId, aenderungsNummer, zwischenstand) {
        spielAblage.aenderung()
    }

    init {
        scope.launch(Dispatchers.IO) {
            try {
                val persistenz = RoomSpielPersistenz.oeffnen(application.applicationContext)
                tabellenSpeicher = persistenz.legacyTabellenSpeicher
                spielAblage = persistenz.spielAblage
                datenbankBereit.complete(Unit)

                launch {
                    tabellenSpeicher.observeAlleNachSpiel().collect { spiele ->
                        _spielDatenListe.value = spiele
                    }
                }
                spielAblage.spielstaendeBeobachten().collect { spielstaende ->
                    _spielstaende.value = listOf(testSpielstandUebersicht) +
                        spielstaende.filterNot { spielstand -> spielstand.id == -1L }
                }
            } catch (throwable: Throwable) {
                if (!datenbankBereit.isCompleted) { datenbankBereit.completeExceptionally(throwable) }
                _spielFehler.tryEmit(
                    throwable.message ?: "Spielstände konnten nicht geladen werden.",
                )
            }
        }
    }

    private val _spielstartLaeuft = MutableStateFlow(false)
    val spielstartLaeuft: StateFlow<Boolean> = _spielstartLaeuft.asStateFlow()

    fun alleinWeiterspielen() {
        val original = spielAblauf ?: return
        if (original.zustand.ergebnis?.gewinner == null || !_spielstartLaeuft.compareAndSet(false, true)) return
        val id = aktuelleDaten.first.spielID
        val seed = spielSeed
        scope.launch {
            try {
                aktuellerSpielstandSpeicherauftrag()?.let { speichereSpielstand(it) }
                val (kopie, sitzung) = withContext(Dispatchers.Default) {
                    val kopie = original.alleinspielKopie(id, seed)
                    kopie to kopie.sitzung()
                }
                if (original !== spielAblauf) return@launch
                legeSpielAn(aktuellesSpiel, {}, kopie, sitzung)
            } catch (abbruch: CancellationException) {
                throw abbruch
            } catch (fehler: Exception) {
                _spielFehler.emit("Fortsetzung konnte nicht angelegt werden: ${fehler.message}")
            } finally {
                _spielstartLaeuft.value = false
            }
        }
    }

    fun spielNeuStarten(id: Long, nachErstellen: () -> Unit) {
        if (id < 0 || !_spielstartLaeuft.compareAndSet(false, true)) return
        scope.launch {
            try {
                datenbankBereit.await()
                val neu = withContext(Dispatchers.IO) { spielAblage.neustartLaden(id) }
                    ?: error("Spielstand $id wurde nicht gefunden.")
                val spiel = withContext(Dispatchers.Default) { neu.startzustand.alsSchnellstartSpiel() }
                legeSpielAn(spiel, nachErstellen, neu)
            } catch (abbruch: CancellationException) {
                throw abbruch
            } catch (fehler: Exception) {
                _spielFehler.emit("Neustart fehlgeschlagen: ${fehler.message}")
            } finally {
                _spielstartLaeuft.value = false
            }
        }
    }

    fun erstelleSchnellspiel(nachErstellen: () -> Unit) {
        if (!_spielstartLaeuft.compareAndSet(false, true)) return
        scope.launch {
            try {
                val seed = kotlin.random.Random.nextLong()
                val (zustand, spiel) = withContext(Dispatchers.Default) {
                    val zustand = de.teutonstudio.zentralbank.fachlogik.start.erstelleSchnellspiel(seed)
                    zustand to zustand.alsSchnellstartSpiel()
                }
                legeSpielAn(spiel, nachErstellen, GespeichertesSpiel(id = 0L, startzustand = zustand, seed = seed))
            } catch (abbruch: java.util.concurrent.CancellationException) {
                throw abbruch
            } catch (fehler: Exception) {
                _spielFehler.emit("Schnellstart konnte nicht angelegt werden: ${fehler.message}")
            } finally {
                _spielstartLaeuft.value = false
            }
        }
    }

    fun erstelleSpiel(spiel: Spiel, beiErgebnis: (Boolean) -> Unit) {
        scope.launch {
            try {
                legeSpielAn(spiel, nachErstellen = {})
            } catch (abbruch: CancellationException) {
                throw abbruch
            } catch (throwable: Throwable) {
                beiErgebnis(false)
                _spielFehler.emit(
                    throwable.message?.let { "Spielstand konnte nicht angelegt werden: $it" }
                        ?: "Spielstand konnte nicht angelegt werden.",
                )
                return@launch
            }
            beiErgebnis(true)
        }
    }

    private suspend fun legeSpielAn(
        spiel: Spiel,
        nachErstellen: () -> Unit,
        vorbereitet: GespeichertesSpiel? = null,
        sitzung: SpielSitzung? = null,
    ) {
        require(spiel.preisinflationswarenkorb.isNotEmpty()) {
            "Der Inflationswarenkorb braucht mindestens einen Rohstoff."
        }
        val daten = spiel.zuSpeicherDaten()
        datenbankBereit.await()
        val gameID = withContext(Dispatchers.IO) { tabellenSpeicher.insertSpielSatz(daten) }
        check(gameID > 0) { "Spielstand konnte nicht angelegt werden." }
        val gespeicherteDaten = daten.first.copy(spielID = gameID) to daten.second
        setzeAktuellesSpiel(spiel, gespeicherteDaten, vorbereitet?.copy(id = gameID), neuesSpiel = true, vorbereiteteSitzung = sitzung)
        aktuellerSpielstandSpeicherauftrag()?.let { speichereSpielstand(it) }
        nachErstellen()
    }

    val vernichteSpiel = { id: Long -> vernichteSpiel(id) }
    private fun vernichteSpiel(id: Long) {
        val aenderungsNummer = naechsteAblageAenderung.incrementAndGet()
        ablageReihenfolge.vormerken(id, aenderungsNummer)
        scope.launch(Dispatchers.IO) {
            try {
                datenbankBereit.await()
                ablageAendern(id, aenderungsNummer) {
                    spielLoeschen(id)
                }
            } catch (throwable: Throwable) {
                _spielFehler.emit(
                    throwable.message ?: "Spielstand $id konnte nicht gelöscht werden.",
                )
            }
        }
    }

    val ladeSpiel = { id: Long, nachLaden: () -> Unit ->
        ladeSpiel(id, nachLaden)
    }
    private fun ladeSpiel(id: Long, nachLaden: () -> Unit) {
        if (!_spielstartLaeuft.compareAndSet(false, true)) return
        scope.launch(Dispatchers.IO) {
            try {
                datenbankBereit.await()
                ladeSpielDaten(id)
                withContext(Dispatchers.Main) { nachLaden() }
            } catch (abbruch: java.util.concurrent.CancellationException) {
                throw abbruch
            } catch (throwable: Throwable) {
                _spielFehler.emit(
                    throwable.message?.let { "Spielstand konnte nicht geladen werden: $it" }
                        ?: "Spielstand konnte nicht geladen werden."
                )
            } finally {
                _spielstartLaeuft.value = false
            }
        }
    }
    private suspend fun ladeSpielDaten(id: Long) {
        if (id == -1L) {
            val (testSpiel, fachstand) = erstelleTestSpielstand()
            val testDaten = testSpiel.zuSpeicherDaten().let { (spiel, daten) ->
                spiel.copy(spielID = -1) to daten
            }
            setzeAktuellesSpiel(
                spiel = testSpiel,
                daten = testDaten,
                gespeichertesSpiel = fachstand,
            )
            return
        }
        val gespeichertesSpiel = spielAblage.spielLaden(id)?.fuerAktuelleRegeln()
            ?: error("Spielstand $id wurde nicht gefunden.")
        require(
            gespeichertesSpiel.schemaVersion == AKTUELLE_SPIELSTAND_SCHEMA_VERSION &&
                gespeichertesSpiel.kompatibilitaetsFehler() == null,
        ) {
            "Dieser Spielstand verwendet ältere Regeln und bleibt unverändert gespeichert. " +
                "Er kann nicht mit dieser App fortgesetzt werden."
        }
        val wirtschaftsdaten = _spielDatenListe.value.entries
            .firstOrNull { (spiel, _) -> spiel.spielID == id }
            ?.let { (spiel, daten) -> spiel to daten }
            ?: if (::aktuelleDaten.isInitialized && aktuelleDaten.first.spielID == id) {
                aktuelleDaten
            } else {
                null
            }
            ?: error(
                "Spielstand $id besitzt keine Wirtschaftsdaten für die Oberfläche.",
            )
        val (spielDaten, tabellenDaten) = wirtschaftsdaten
        setzeAktuellesSpiel(
            spiel = tabellenDaten.zuSpiel(
                daten = spielDaten,
                karte = gespeichertesSpiel.startzustand.karte,
            ),
            daten = spielDaten to tabellenDaten,
            gespeichertesSpiel = gespeichertesSpiel,
        )
    }

    fun kriegErklaeren(aggressor: String, verteidiger: String) {
        val zustand = spielAblauf?.vorschauZustand
        val aggressorId = zustand?.spieler?.firstOrNull { it.name == aggressor }?.id
        val verteidigerId = zustand?.spieler?.firstOrNull { it.name == verteidiger }?.id
        if (aggressorId == null || verteidigerId == null) {
            _spielFehler.tryEmit("Die Kriegsparteien konnten nicht zugeordnet werden.")
            return
        }
        wendeAktionAn(SpielAktion.KriegErklaeren(aggressorId, verteidigerId))
    }

    fun friedenSchliessen(spielerA: String, spielerB: String) {
        val zustand = spielAblauf?.vorschauZustand
        val spielerAId = zustand?.spieler?.firstOrNull { it.name == spielerA }?.id
        val spielerBId = zustand?.spieler?.firstOrNull { it.name == spielerB }?.id
        if (spielerAId == null || spielerBId == null) {
            _spielFehler.tryEmit("Die Friedensparteien konnten nicht zugeordnet werden.")
            return
        }
        val krieg = zustand.konflikte.firstOrNull { it.betrifft(spielerAId, spielerBId) }
        if (krieg == null) {
            _spielFehler.tryEmit("Zwischen den gewählten Spielern besteht kein Krieg.")
            return
        }
        wendeAktionAn(
            SpielAktion.UnabhaengigenFriedenSchliessen(spielerAId, krieg.id, spielerBId),
        )
    }

    fun aktionsMenueOeffnen() {
        aktionsMenueJob?.cancel()
        val zustand = spielAblauf?.vorschauZustand ?: return
        val beginn = System.nanoTime()
        val uebersicht = AktionsMenueAuswertung.uebersicht(zustand) ?: return
        val spieler = zustand.spieler.firstOrNull { it.id == uebersicht.spieler } ?: return
        aktionsMenueGeneration++
        aktionsMenueEintraege = emptyMap()
        aktionsMenueBewegungsZiele = emptyMap()
        ausstehendeAktionsMenueAktion = null
        _aktionsMenueZustand.value = AktionsMenueZustand(
            aktiverSpieler = spieler.name,
            bereiche = uebersicht.bereiche.map { status ->
                AktionsBereichEintrag(
                    bereich = status.bereich.zuUiBereich(),
                    beschriftung = status.bereich.anzeigeName(),
                    verfuegbar = status.verfuegbar,
                    anzahl = status.anzahl,
                )
            },
            kiStil = spieler.spielstil,
        )
        protokolliereAktionsMenue("Übersicht", beginn, uebersicht.bereiche.size, 0)
    }

    fun aktionsMenueSchliessen() {
        aktionsMenueGeneration++
        aktionsMenueJob?.cancel()
        aktionsMenueJob = null
        aktionsMenueEintraege = emptyMap()
        aktionsMenueBewegungsZiele = emptyMap()
        ausstehendeAktionsMenueAktion = null
        _aktionsMenueZustand.value = null
    }

    fun aktionsMenueNavigationVerbrauchen() { _aktionsMenueNavigation.value = null }

    fun aktionsBereichAuswaehlen(bereich: AktionsBereich) {
        when (bereich) {
            AktionsBereich.HANDEL -> {
                aktionsMenueSchliessen()
                _aktionsMenueNavigation.value = AktionsMenueNavigationZiel.HANDEL
                return
            }
            AktionsBereich.ANLEIHEN -> {
                aktionsMenueSchliessen()
                _aktionsMenueNavigation.value = AktionsMenueNavigationZiel.ANLEIHEN
                return
            }
            AktionsBereich.KI -> {
                _aktionsMenueZustand.value = _aktionsMenueZustand.value?.copy(ausgewaehlterBereich = bereich)
                return
            }
            else -> ladeAktionsBereich(bereich)
        }
    }

    fun aktionsEintragAuswaehlen(id: String) {
        val eintrag = aktionsMenueEintraege[id] ?: return
        if (eintrag.aktion == AktionsMenueAktion.TRUPPENSTAPEL_AUSWAEHLEN) {
            ladeBewegungsZiele(eintrag)
            return
        }
        ausstehendeAktionsMenueAktion = id
        _aktionsMenueZustand.value = _aktionsMenueZustand.value?.copy(
            bestaetigung = AktionsBestaetigung("Aktion bestätigen", eintrag.titel, eintrag.id),
        )
    }

    fun aktionsMenueBestaetigen(): Boolean {
        val id = ausstehendeAktionsMenueAktion ?: return false
        val eintrag = aktionsMenueEintraege[id] ?: return false
        val aktion = AktionsMenueAuswertung.konkreteAktion(
            spielAblauf?.vorschauZustand ?: return false,
            eintrag,
            aktionsMenueBewegungsZiele[id],
        ) ?: return false
        ausstehendeAktionsMenueAktion = null
        val erfolgreich = wendeAktionAn(aktion)
        if (!erfolgreich) {
            _aktionsMenueZustand.value = _aktionsMenueZustand.value?.copy(
                bestaetigung = null,
                fehler = "Die Aktion wurde vom aktuellen Spielzustand abgelehnt.",
            )
        }
        return erfolgreich
    }

    fun aktionsMenueAbbrechen() {
        ausstehendeAktionsMenueAktion = null
        _aktionsMenueZustand.value = _aktionsMenueZustand.value?.copy(bestaetigung = null)
    }

    fun aktionsMenueErneutVersuchen() {
        _aktionsMenueZustand.value?.ausgewaehlterBereich?.let(::ladeAktionsBereich)
    }

    fun aktionsMenueKiStilSetzen(stil: SpielerStil) {
        val spieler = spielAblauf?.vorschauZustand?.aktiverSpieler ?: return
        if (!wendeAktionAn(SpielAktion.SpielerStilSetzen(spieler, stil))) {
            _aktionsMenueZustand.value = _aktionsMenueZustand.value?.copy(
                fehler = "Der KI-Stil konnte nicht gespeichert werden.",
            )
        }
    }

    private fun diplomatieAnzeige(stand: SpielZustand, eintrag: DomainAktionsEintrag): AngezeigteAktion {
        val namen = stand.spieler.associate { it.id to it.name }
        val vertrag = eintrag.vertrag?.let { id -> stand.friedensvertraege.find { it.id.wert == id } }
        val konflikt = eintrag.konflikt?.let { id -> stand.konflikte.find { it.id == id } }
        val gruppe = eintrag.zielSpieler?.let { namen[it] ?: it.wert }
            ?: (vertrag?.beteiligteSpieler ?: konflikt?.teilnehmer)?.map { namen[it] ?: it.wert }?.sorted()?.joinToString()
        val beschreibung = when {
            vertrag != null -> buildList {
                add("Vertrag ${vertrag.id.wert} · ${vertrag.angenommenVon.size} von ${vertrag.beteiligteSpieler.size} zugestimmt")
                val offen = vertrag.beteiligteSpieler - vertrag.angenommenVon
                if (offen.isNotEmpty()) add("Ausstehend · " + offen.joinToString { namen[it] ?: it.wert })
                vertrag.schuldUebertragungen.forEach { add("${namen[it.verlierer] ?: it.verlierer.wert} · ${it.betrag.zuMarkString()} Schulden") }
            }.joinToString("\n")
            eintrag.aktion == AktionsMenueAktion.WAFFENSTILLSTAND_ANNEHMEN ->
                "Antwort ausstehend · Mit der Annahme beginnt der Waffenstillstand."
            eintrag.aktion == AktionsMenueAktion.WAFFENSTILLSTAND_ANBIETEN ->
                "Die Gegenseite muss vor Zugende antworten oder du ziehst das Angebot zurück."
            else -> null
        }
        return AngezeigteAktion(eintrag.id, eintrag.titel, beschreibung, beteiligte = gruppe)
    }

    private fun ladeAktionsBereich(bereich: AktionsBereich) {
        val zustand = _spielZustand.value ?: return
        val generation = ++aktionsMenueGeneration
        val beginn = System.nanoTime()
        aktionsMenueJob?.cancel()
        _aktionsMenueZustand.value = _aktionsMenueZustand.value?.copy(
            ausgewaehlterBereich = bereich,
            eintraege = emptyList(),
            wirdGeladen = true,
            fehler = null,
            bestaetigung = null,
        )
        aktionsMenueJob = scope.launch(Dispatchers.Default) {
            runCatching { AktionsMenueAuswertung.eintraege(zustand, bereich.zuDomainBereich()) }
                .onSuccess { eintraege ->
                    if (generation == aktionsMenueGeneration && _spielZustand.value === zustand) {
                        aktionsMenueEintraege = eintraege.associateBy { it.id }
                        _aktionsMenueZustand.value = _aktionsMenueZustand.value?.copy(
                            eintraege = eintraege.map { eintrag ->
                                if (bereich == AktionsBereich.DIPLOMATIE) diplomatieAnzeige(zustand, eintrag)
                                else AngezeigteAktion(eintrag.id, eintrag.titel)
                            },
                            wirdGeladen = false,
                        )
                        protokolliereAktionsMenue("Bereich ${bereich.name}", beginn, eintraege.size, 0)
                    }
                }.onFailure { fehler ->
                    if (generation == aktionsMenueGeneration) _aktionsMenueZustand.value = _aktionsMenueZustand.value?.copy(
                        wirdGeladen = false,
                        fehler = fehler.message ?: "Der Aktionsbereich konnte nicht geladen werden.",
                    )
                }
        }
    }

    private fun ladeBewegungsZiele(stapel: DomainAktionsEintrag) {
        val anzeige = _spielZustand.value ?: return
        val zustand = spielAblauf?.vorschauZustand ?: return
        val spieler = zustand.aktiverSpieler ?: return
        val generation = ++aktionsMenueGeneration
        val beginn = System.nanoTime()
        aktionsMenueJob?.cancel()
        _aktionsMenueZustand.value = _aktionsMenueZustand.value?.copy(wirdGeladen = true, fehler = null)
        aktionsMenueJob = scope.launch(Dispatchers.Default) {
            runCatching {
                TruppenWege.erreichbareZiele(zustand, spieler, stapel.einheitenIds) { ensureActive() }
            }
                .onSuccess { ziele ->
                    if (generation == aktionsMenueGeneration && _spielZustand.value === anzeige) {
                        val eintraege = ziele.mapIndexed { index, ziel ->
                            val id = "bewegung:${stapel.id}:$index"
                            id to stapel.copy(id = id, aktion = AktionsMenueAktion.TRUPPEN_BEWEGEN, titel = "Nach $ziel bewegen")
                        }
                        aktionsMenueEintraege = eintraege.toMap()
                        aktionsMenueBewegungsZiele = eintraege.mapIndexed { index, (id, _) -> id to ziele[index] }.toMap()
                        _aktionsMenueZustand.value = _aktionsMenueZustand.value?.copy(
                            eintraege = eintraege.map { (id, eintrag) -> AngezeigteAktion(id, eintrag.titel) },
                            wirdGeladen = false,
                        )
                        protokolliereAktionsMenue("Truppenziele", beginn, ziele.size, 0)
                    }
                }.onFailure { fehler ->
                    if (generation == aktionsMenueGeneration) _aktionsMenueZustand.value = _aktionsMenueZustand.value?.copy(
                        wirdGeladen = false,
                        fehler = fehler.message ?: "Die Bewegungsziele konnten nicht geladen werden.",
                    )
                }
        }
    }

    private fun DomainAktionsBereich.zuUiBereich(): AktionsBereich = AktionsBereich.valueOf(name)
    private fun AktionsBereich.zuDomainBereich(): DomainAktionsBereich = DomainAktionsBereich.valueOf(name)
    private fun DomainAktionsBereich.anzeigeName(): String = when (this) {
        DomainAktionsBereich.KONFLIKT -> "Konflikt"
        DomainAktionsBereich.DIPLOMATIE -> "Diplomatie"
        DomainAktionsBereich.TRUPPEN -> "Truppen"
        DomainAktionsBereich.HANDEL -> "Handel"
        DomainAktionsBereich.ANLEIHEN -> "Anleihen"
        DomainAktionsBereich.ZUG -> "Zug"
        DomainAktionsBereich.KI -> "KI"
    }

    private fun protokolliereAktionsMenue(
        abschnitt: String,
        beginnNanos: Long,
        kandidaten: Int,
        vollstaendigGeprueft: Int,
    ) {
        if (BuildConfig.DEBUG) {
            val dauerMs = (System.nanoTime() - beginnNanos) / 1_000_000.0
            Log.d(
                "AktionsMenue",
                "$abschnitt: ${"%.2f".format(java.util.Locale.ROOT, dauerMs)} ms, " +
                    "Kandidaten=$kandidaten, vollständigGeprüft=$vollstaendigGeprueft",
            )
        }
    }
}
