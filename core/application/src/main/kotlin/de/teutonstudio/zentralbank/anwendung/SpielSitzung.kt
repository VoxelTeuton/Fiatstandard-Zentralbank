package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.ablauf.EreignisVerlauf
import de.teutonstudio.zentralbank.fachlogik.ablauf.SpielAblauf
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsMenueAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.SpielEngine
import de.teutonstudio.zentralbank.fachlogik.engine.SpielSchrittErgebnis
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.engine.TypisierteAktionsAuswahl
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt
import de.teutonstudio.zentralbank.fachlogik.planung.*
import java.util.UUID
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

/** Verwaltet genau eine geladene, UI-unabhängige Spielsitzung. */
class SpielSitzung(
    startzustand: SpielZustand,
    ereignisse: List<SpielEreignis> = emptyList(),
    private val engine: SpielEngine = StandardSpielEngine(automatischenProzugBeginnen = false),
    planungen: Map<String, PhasenPlan> = emptyMap(),
    einigungen: List<PhasenEinigung> = emptyList(),
    planungsRevision: Long = 0L,
    private val auftraege: Map<String, Auftragsbeleg> = emptyMap(),
    private val herkunft: Herkunft? = null,
) {
    var botFortschritt: BotFortschritt = BotFortschritt()
        internal set

    private val plaene = planungen.toMutableMap()
    private data class VorschauCache(val basis: SpielZustand, val plan: PhasenPlan, val auswertung: PlanAuswertung)
    private var vorschauCache: VorschauCache? = null
    private data class AlternativenCache(val basis: SpielZustand, val plan: PhasenPlan, val id: String, val aktionen: List<SpielAktion>)
    private var alternativenCache: AlternativenCache? = null
    private val vereinbarungen = einigungen.toMutableList()
    var planungsRevision: Long = planungsRevision
        private set
    val planungen: Map<String, PhasenPlan> get() = plaene.toMap()
    val einigungen: List<PhasenEinigung> get() = vereinbarungen.toList()
    val revision: Long get() = fachEreignisse.size.toLong() + planungsRevision

    private val ablauf = SpielAblauf(startzustand, ereignisse)
    private val _zustand = MutableStateFlow(vorschauZustand)
    private val _anwendungsEreignisse = MutableSharedFlow<SpielAnwendungsEreignis>(
        extraBufferCapacity = 16,
    )

    val zustandsFluss: StateFlow<SpielZustand> = _zustand.asStateFlow()
    val anwendungsEreignisse: SharedFlow<SpielAnwendungsEreignis> =
        _anwendungsEreignisse.asSharedFlow()

    val startzustand: SpielZustand
        get() = ablauf.startzustand

    val zustand: SpielZustand
        get() = ablauf.zustand

    val ereignisVerlauf: EreignisVerlauf
        get() = ablauf.ereignisVerlauf

    val fachEreignisse: List<SpielEreignis>
        get() = ablauf.ereignisVerlauf.angewandteEreignisse

    fun planFuer(spieler: SpielerId): PhasenPlan? {
        val zug = zustand.zugStatus ?: return null
        if (zustand.spielabschnitt != Spielabschnitt.REGULAER || zug.spieler != spieler) return null
        return plaene[spieler.wert] ?: PhasenPlan(spieler, zug.zugId, zug.phase, revision)
    }

    @Synchronized
    fun planAuswertung(spieler: SpielerId): PlanAuswertung? = planFuer(spieler)?.let {
        wertePlanAus(zustand, it)
    }

    @Synchronized
    fun phasenRohstoffBestand(spieler: SpielerId): PhasenRohstoffBestand? {
        val plan = planFuer(spieler) ?: return null
        val auswertung = wertePlanAus(zustand, plan)
        val start = ablauf.phasenStartZustand
        val anfang = when {
            start === zustand -> auswertung.rohstoffeVorPlan
            plan.phase == ZugPhase.Prozug && start.zugStatus?.prozug?.begonnen == false ->
                wertePlanAus(start, plan.copy(eintraege = emptyList()), cacheErgebnis = false).rohstoffeVorPlan
            else -> start.spieler.first { it.id == spieler }.rohstoffe
        }
        return PhasenRohstoffBestand(
            spieler, plan.zugId, plan.phase, anfang, auswertung.rohstoffeVorPlan,
            auswertung.vorschau.spieler.first { it.id == spieler }.rohstoffe,
        )
    }

    private fun wertePlanAus(basis: SpielZustand, plan: PhasenPlan, cacheErgebnis: Boolean = true): PlanAuswertung {
        vorschauCache?.takeIf { it.basis === basis && it.plan == plan }?.let { return it.auswertung }
        return PhasenPlanAuswertung.auswerten(basis, plan, engine).also {
            if (cacheErgebnis) vorschauCache = VorschauCache(basis, plan, it)
        }
    }

    val vorschauZustand: SpielZustand
        get() = zustand.aktiverSpieler?.let { planAuswertung(it)?.vorschau } ?: zustand

    /** Benutzereingaben planen; nur explizite Phasenabschlüsse übernehmen Bestandsänderungen. */
    @Synchronized
    fun planungsAktionAnwenden(aktion: SpielAktion): Result<SpielSchrittErgebnis> = runCatching {
        if (zustand.spielabschnitt != Spielabschnitt.REGULAER || zustand.zugStatus == null) {
            return@runCatching aktionAnwenden(aktion).getOrThrow()
        }
        val spieler = requireNotNull(zustand.aktiverSpieler)
        val plan = requireNotNull(planFuer(spieler))
        when {
            aktion.istSofortigeVerhandlung() -> {
                if (zustand.mk3 && plan.eintraege.isNotEmpty()) {
                    val probe = engine.anwenden(zustand, aktion).getOrThrow().zustand
                    pruefeAenderung(probe, plan)
                }
                val ergebnis = aktionAnwenden(aktion).getOrThrow()
                return@runCatching ergebnis.copy(zustand = vorschauZustand)
            }
            aktion.istAnnahme() -> {
                require((zustand.mk3 && aktion is SpielAktion.HandelsangebotAnnehmen &&
                    zustand.handelsAngebote.singleOrNull { it.id == aktion.angebot }?.mindestabnahme != null) ||
                    vereinbarungen.none { it.status == EinigungsStatus.AUSSTEHEND && gleicheEinigung(it.aktion, aktion) }) {
                    "Für dieses Angebot liegt bereits eine ausstehende Einigung vor."
                }
                val beteiligte = beteiligte(aktion)
                val eintrag = PlanEintrag(UUID.randomUUID().toString(), aktion, UUID.randomUUID().toString(), fest = zustand.mk3)
                val neu = plan.copy(eintraege = plan.eintraege + eintrag)
                // Die Annahme wird auf der vollständigen Planung geprüft, führt aber noch nichts aus.
                val pruefung = wertePlanAus(zustand, neu)
                require(pruefung.konflikte.none { it.eintragId == eintrag.id }) {
                    pruefung.konflikte.firstOrNull { it.eintragId == eintrag.id }?.meldung.orEmpty()
                }
                val beleg = if (zustand.mk3 && aktion is SpielAktion.HandelsangebotAnnehmen)
                    pruefung.vorschau.handelsbelege.last().nummer else requireNotNull(eintrag.einigungId)
                vereinbarungen += PhasenEinigung(beleg, aktion, spieler, plan.zugId, plan.phase, beteiligte)
                plaene[spieler.wert] = neu.copy(eintraege = plan.eintraege + eintrag.copy(einigungId = beleg))
            }
            aktion is SpielAktion.ProzugBeginnen -> {
                require(plan.phase == ZugPhase.Prozug && aktion.zugId == plan.zugId) { "Die Prozug-Auswahl ist veraltet." }
                plaene[spieler.wert] = plan
            }
            aktion is SpielAktion.ProzugVarianteAnwenden -> {
                require(plan.phase == ZugPhase.Prozug && aktion.zugId == plan.zugId) { "Die Prozug-Auswahl ist veraltet." }
                val auswahl = de.teutonstudio.zentralbank.fachlogik.auswertung.ProzugAuswertung.plan(vorschauZustand)
                require(auswahl?.varianten?.any { it.ausfuehrbar && it.schritte == aktion.schritte } == true) {
                    "Die Prozug-Auswahl ist nicht mehr ausführbar."
                }
                val schritte = aktion.schritte.map { schritt ->
                    when (schritt) {
                        is SpielAktion.ProzugVariantenSchritt.Versorgen -> SpielAktion.VerwaltungsstandortVersorgen(plan.zugId, schritt.ecke)
                        is SpielAktion.ProzugVariantenSchritt.Verarbeiten -> SpielAktion.VerarbeitungAusfuehren(plan.zugId, schritt.feld, 1)
                    }
                }
                val zahlungen = requireNotNull(vorschauZustand.zugStatus).prozug.let { prozug ->
                    prozug.verbindlichkeiten.filter { it.id !in prozug.beglicheneVerbindlichkeiten }
                        .map { SpielAktion.VerbindlichkeitBegleichen(plan.zugId, it.id) }
                }
                plaene[spieler.wert] = plan.copy(eintraege = plan.eintraege + (schritte + zahlungen).map {
                    PlanEintrag(UUID.randomUUID().toString(), it)
                })
            }
            aktion is SpielAktion.ProzugAbschliessen || aktion == SpielAktion.ZugBeenden -> {
                require((plan.phase == ZugPhase.Prozug && aktion is SpielAktion.ProzugAbschliessen && aktion.zugId == plan.zugId) ||
                    (plan.phase == ZugPhase.Epizug && aktion == SpielAktion.ZugBeenden)) { "Der Abschluss passt nicht zur aktuellen Phase." }
                val pruefung = requireNotNull(planAuswertung(spieler))
                require(pruefung.konflikte.isEmpty()) { pruefung.konflikte.joinToString(" ") { it.meldung } }
                val vorschauZug = pruefung.vorschau.zugStatus
                val phaseBereitsBeendet = pruefung.vorschau.ergebnis != null || vorschauZug == null ||
                    vorschauZug.zugId != plan.zugId || vorschauZug.spieler != spieler || vorschauZug.phase != plan.phase
                val abschluss = if (phaseBereitsBeendet) emptyList() else engine.anwenden(pruefung.vorschau, aktion).getOrThrow().ereignisse
                val ergebnis = legacyEreignisseAtomarAnwenden(pruefung.ereignisse + abschluss).getOrThrow()
                plaene.remove(spieler.wert)
                vereinbarungen.replaceAll { if (it.zugId == plan.zugId && it.phase == plan.phase && it.status == EinigungsStatus.AUSSTEHEND)
                    it.copy(status = EinigungsStatus.AUSGEFUEHRT) else it }
                planungsRevision++
                return@runCatching ergebnis.copy(zustand = vorschauZustand)
            }
            else -> {
                val eintrag = PlanEintrag(UUID.randomUUID().toString(), aktion)
                val neu = plan.copy(eintraege = plan.eintraege + eintrag)
                val pruefung = wertePlanAus(zustand, neu)
                require(pruefung.konflikte.none { it.eintragId == eintrag.id }) {
                    pruefung.konflikte.firstOrNull { it.eintragId == eintrag.id }?.meldung.orEmpty()
                }
                plaene[spieler.wert] = neu
            }
        }
        planungsRevision++
        SpielSchrittErgebnis(vorschauZustand, emptyList())
    }.onSuccess { _zustand.value = it.zustand }

    @Synchronized
    fun legacyEreignisPlanen(ereignis: SpielEreignis): Result<SpielSchrittErgebnis> = runCatching {
        // Nur die bisherige lokale Handelsbrücke zulassen, keine beliebigen Systemereignisse.
        require(ereignis is SpielEreignis.AnleiheGekauft || ereignis is SpielEreignis.AnleiheVerkauft) {
            "Dieses Ereignis muss über eine Spieleraktion geplant werden."
        }
        val spieler = requireNotNull(zustand.aktiverSpieler)
        val plan = requireNotNull(planFuer(spieler))
        val eintrag = PlanEintrag(UUID.randomUUID().toString(), legacyEreignis = ereignis)
        val neu = plan.copy(eintraege = plan.eintraege + eintrag)
        val auswertung = PhasenPlanAuswertung.auswerten(zustand, neu, engine)
        require(auswertung.konflikte.none { it.eintragId == eintrag.id }) {
            auswertung.konflikte.first { it.eintragId == eintrag.id }.meldung
        }
        plaene[spieler.wert] = neu
        planungsRevision++
        SpielSchrittErgebnis(auswertung.vorschau, emptyList())
    }.onSuccess { _zustand.value = it.zustand }

    @Synchronized
    fun lokalerVertrag(angebot: SpielAktion.HandelsangebotErstellen, gegenkuerzel: String = ""): Result<SpielSchrittErgebnis> = runCatching {
        require(zustand.mk3 && angebot.spieler == zustand.aktiverSpieler)
        val partner = requireNotNull(angebot.empfaenger)
        val gegenzeichnung = SpielAktion.HandelsangebotAnnehmen(partner,
            de.teutonstudio.zentralbank.fachlogik.modell.HandelsAngebotId(zustand.naechsteAngebotsNummer), kuerzel = gegenkuerzel)
        // Erst nach Prüfung beider Erklärungen den von beiden Personen freigegebenen Handel eintragen.
        val probe = alsGespeichertesSpiel(0).sitzung(engine)
        probe.planungsAktionAnwenden(angebot).getOrThrow()
        probe.planungsAktionAnwenden(gegenzeichnung).getOrThrow()
        planungsAktionAnwenden(angebot).getOrThrow()
        planungsAktionAnwenden(gegenzeichnung).getOrThrow()
    }

    @Synchronized
    fun planungsAktionenAnwenden(aktionen: List<SpielAktion>): Result<SpielSchrittErgebnis> = runCatching {
        if (zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL) return@runCatching aktionenAtomarAnwenden(aktionen).getOrThrow()
        require(aktionen.isNotEmpty() && aktionen.none { it.istPhasenSteuerung() || it.istSofortigeVerhandlung() || it.istAnnahme() }) {
            "Ein Planungsstapel darf nur gewöhnliche Planschritte enthalten."
        }
        val vorher = planungen
        val revisionVorher = planungsRevision
        try {
            aktionen.map { planungsAktionAnwenden(it).getOrThrow() }.last()
        } catch (fehler: Throwable) {
            plaene.clear()
            plaene.putAll(vorher)
            planungsRevision = revisionVorher
            _zustand.value = vorschauZustand
            throw fehler
        }
    }

    fun planAlternativen(spieler: SpielerId, id: String): List<SpielAktion> {
        val (grundzustand, plan, index) = synchronized(this) {
            val plan = planFuer(spieler) ?: run { alternativenCache = null; return emptyList() }
            val basis = zustand
            alternativenCache?.takeIf { it.basis === basis && it.plan == plan && it.id == id }?.let { return it.aktionen }
            val index = plan.eintraege.indexOfFirst { it.id == id }
            if (index < 0 || plan.eintraege[index].einigungId != null || plan.eintraege[index].aktion == null) return emptyList()
            Triple(basis, plan, index)
        }
        // Nur den Snapshot erfassen, nicht die ganze Vorschau unter der Sitzungssperre berechnen.
        val basis = PhasenPlanAuswertung.auswerten(grundzustand, plan.copy(eintraege = plan.eintraege.take(index)), engine).vorschau
        val alternativen = when (val aktion = requireNotNull(plan.eintraege[index].aktion)) {
            is SpielAktion.KriegsEinheitBewegen ->
                AktionsMenueAuswertung.legaleBewegungen(basis, spieler, setOf(aktion.id), engine)
            is SpielAktion.KriegsEinheitenBewegen -> {
                val ids = aktion.ids.toSet()
                if (ids.size == aktion.ids.size) AktionsMenueAuswertung.legaleBewegungen(basis, spieler, ids, engine)
                else emptyList()
            }
            else -> {
                val klasse = aktion::class
                val kandidaten = if (engine is TypisierteAktionsAuswahl) {
                    engine.erlaubteAktionenVomTyp(basis, spieler, klasse)
                } else engine.erlaubteAktionen(basis, spieler)
                kandidaten.filter { it::class == klasse && !it.istPhasenSteuerung() }
            }
        }
        synchronized(this) {
            if (zustand === grundzustand && planFuer(spieler) == plan) {
                alternativenCache = AlternativenCache(grundzustand, plan, id, alternativen)
            }
        }
        return alternativen
    }

    @Synchronized
    fun planLegacyPreisAendern(spieler: SpielerId, id: String, preis: de.teutonstudio.zentralbank.fachlogik.modell.Geld): Result<Unit> = runCatching {
        require(preis >= de.teutonstudio.zentralbank.fachlogik.modell.Geld.NULL) { "Der Preis darf nicht negativ sein." }
        val plan = requireNotNull(planFuer(spieler)) { "Keine aktive Planung für diesen Spieler." }
        val alt = requireNotNull(plan.eintraege.singleOrNull { it.id == id }) { "Der Planschritt existiert nicht mehr." }
        val ereignis = when (val legacy = alt.legacyEreignis) {
            is SpielEreignis.AnleiheGekauft -> legacy.copy(preis = preis)
            is SpielEreignis.AnleiheVerkauft -> legacy.copy(preis = preis)
            else -> error("Dieser Planschritt besitzt keinen bearbeitbaren Handelspreis.")
        }
        val neu = plan.copy(eintraege = plan.eintraege.map {
            if (it.id == id) it.copy(legacyEreignis = ereignis) else it
        })
        if (zustand.mk3) pruefeAenderung(zustand, neu)
        plaene[spieler.wert] = neu
        planungsRevision++
        _zustand.value = vorschauZustand
    }

    @Synchronized
    fun planEintragAendern(spieler: SpielerId, id: String, ersatz: SpielAktion? = null): Result<Unit> = runCatching {
        val plan = requireNotNull(planFuer(spieler)) { "Keine aktive Planung für diesen Spieler." }
        val alt = requireNotNull(plan.eintraege.singleOrNull { it.id == id }) { "Der Planschritt existiert nicht mehr." }
        require(ersatz == null || (!ersatz.istPhasenSteuerung() && !ersatz.istSofortigeVerhandlung() && !ersatz.istAnnahme())) {
            "Diese Aktion ist kein bearbeitbarer Planschritt."
        }
        require(alt.einigungId == null || ersatz == null) { "Einigungen können aufgehoben, aber nicht einseitig geändert werden." }
        require(!alt.fest) { "Ein unterschriebener Vertrag bleibt verbindlich." }
        val neu = plan.copy(eintraege = plan.eintraege.mapNotNull {
            if (it.id != id) it else ersatz?.let { aktion -> it.copy(aktion = aktion, legacyEreignis = null) }
        })
        if (zustand.mk3) pruefeAenderung(zustand, neu)
        plaene[spieler.wert] = neu
        alt.einigungId?.let { einigung -> vereinbarungen.replaceAll {
            if (it.id == einigung) it.copy(status = EinigungsStatus.AUFGEHOBEN) else it
        } }
        planungsRevision++
        _zustand.value = vorschauZustand
    }

    private fun pruefeAenderung(basis: SpielZustand, neu: PhasenPlan) {
        val konflikt = wertePlanAus(basis, neu, cacheErgebnis = false).konflikte.firstOrNull() ?: return
        val fehlt = konflikt.fehlmengen.entries.joinToString { (art, menge) -> "$menge ${art.name.lowercase()}" }
        error("Schritt ${konflikt.position ?: 1} · ${konflikt.meldung}" +
            if (fehlt.isBlank()) "" else " Es fehlen $fehlt.")
    }

    @Synchronized
    fun planEintragVerschieben(spieler: SpielerId, id: String, ziel: Int): Result<Unit> = runCatching {
        val plan = requireNotNull(planFuer(spieler))
        val liste = plan.eintraege.toMutableList()
        val index = liste.indexOfFirst { it.id == id }
        require(index >= 0 && ziel in liste.indices && !liste[index].fest)
        liste.add(ziel, liste.removeAt(index))
        val neu = plan.copy(eintraege = liste)
        pruefeAenderung(zustand, neu)
        plaene[spieler.wert] = neu
        planungsRevision++
        _zustand.value = vorschauZustand
    }

    @Synchronized
    fun planZuruecksetzen(spieler: SpielerId): Result<Unit> = runCatching {
        val plan = requireNotNull(planFuer(spieler)) { "Keine aktive Planung für diesen Spieler." }
        val fest = plan.eintraege.filter { it.fest }
        if (fest.isNotEmpty()) pruefeAenderung(zustand, plan.copy(eintraege = fest))
        val ids = plan.eintraege.filterNot { it.fest }.mapNotNull { it.einigungId }.toSet()
        vereinbarungen.replaceAll { if (it.id in ids) it.copy(status = EinigungsStatus.AUFGEHOBEN) else it }
        val zug = requireNotNull(zustand.zugStatus)
        plaene[spieler.wert] = PhasenPlan(spieler, zug.zugId, zug.phase, revision, fest)
        planungsRevision++
        _zustand.value = vorschauZustand
    }

    private fun gleicheEinigung(a: SpielAktion, b: SpielAktion): Boolean = when {
        a is SpielAktion.HandelsangebotAnnehmen && b is SpielAktion.HandelsangebotAnnehmen -> a.angebot == b.angebot
        a is SpielAktion.AnleihenangebotAnnehmen && b is SpielAktion.AnleihenangebotAnnehmen -> a.angebot == b.angebot
        else -> a == b
    }

    private fun beteiligte(aktion: SpielAktion): Set<SpielerId> = when (aktion) {
        is SpielAktion.HandelsangebotAnnehmen -> setOf(aktion.spieler, zustand.handelsAngebote.single { it.id == aktion.angebot }.anbieter)
        is SpielAktion.AnleihenangebotAnnehmen -> setOf(aktion.spieler, zustand.anleihenAngebote.single { it.id == aktion.angebot }.anbieter)
        is SpielAktion.FriedensvertragAnnehmen -> zustand.friedensvertraege.single { it.id == aktion.vertrag }.beteiligteSpieler
        else -> error("Keine Vertragsannahme.")
    }

    /** Letzter autoritativer Stand je Runde; Planungsvorschauen werden nicht übernommen. */
    @Synchronized
    fun rundenZustaende(): List<SpielZustand> = ablauf.rundenZustaende()

    @Synchronized
    fun aktionAnwenden(aktion: SpielAktion): Result<SpielSchrittErgebnis> =
        aktionenAtomarAnwenden(listOf(aktion))

    @Synchronized
    fun aktionenAtomarAnwenden(
        aktionen: List<SpielAktion>,
    ): Result<SpielSchrittErgebnis> = runCatching {
        require(aktionen.isNotEmpty()) { "Mindestens eine Aktion ist erforderlich." }
        var pruefzustand = ablauf.zustand
        val ereignisse = buildList {
            aktionen.forEach { aktion ->
                val schritt = engine.anwenden(pruefzustand, aktion).getOrThrow()
                pruefzustand = schritt.zustand
                addAll(schritt.ereignisse)
            }
        }
        ereignisse.forEach { ereignis -> ablauf.ereignisAnwenden(ereignis).getOrThrow() }
        check(ablauf.zustand == pruefzustand) {
            "Engine-Ergebnis und Ereignisrekonstruktion stimmen nicht überein."
        }
        _zustand.value = ablauf.zustand
        val ergebnis = SpielSchrittErgebnis(ablauf.zustand, ereignisse)
        _anwendungsEreignisse.tryEmit(SpielAnwendungsEreignis.AktionenAkzeptiert(ergebnis))
        ergebnis
    }.onFailure { fehler ->
        _anwendungsEreignisse.tryEmit(
            SpielAnwendungsEreignis.AktionAbgelehnt(
                fehler.message ?: "Die Spielaktion wurde abgelehnt.",
            ),
        )
    }

    /** Übergangsbrücke für Android-Abläufe, für die noch keine [SpielAktion] existiert. */
    @Synchronized
    fun legacyEreignisseAtomarAnwenden(
        ereignisse: List<SpielEreignis>,
    ): Result<SpielSchrittErgebnis> = runCatching {
        require(ereignisse.isNotEmpty()) { "Mindestens ein Ereignis ist erforderlich." }
        val pruefablauf = SpielAblauf(ablauf.zustand)
        ereignisse.forEach { ereignis ->
            if (ereignis == SpielEreignis.ZugBeendet) {
                de.teutonstudio.zentralbank.fachlogik.auswertung.WaffenstillstandsAuswertung
                    .zugabschlussSperre(pruefablauf.zustand)?.let(::error)
            }
            pruefablauf.ereignisAnwenden(ereignis).getOrThrow()
        }
        ereignisse.forEach { ereignis -> ablauf.ereignisAnwenden(ereignis).getOrThrow() }
        _zustand.value = ablauf.zustand
        SpielSchrittErgebnis(ablauf.zustand, ereignisse)
    }

    /** Einzelereignis-Brücke für noch nicht auf [SpielAktion] umgestellte Android-Aufrufer. */
    @Synchronized
    fun ereignisAnwenden(ereignis: SpielEreignis): Result<SpielZustand> =
        legacyEreignisseAtomarAnwenden(listOf(ereignis)).map { it.zustand }

    @Synchronized
    fun rueckgaengig(): SpielZustand = ablauf.rueckgaengig().also { _zustand.value = it }

    @Synchronized
    fun wiederholen(): Result<SpielZustand> = ablauf.wiederholen().onSuccess {
        _zustand.value = it
    }

    @Synchronized
    fun erlaubteAktionen(spieler: SpielerId): List<SpielAktion> =
        engine.erlaubteAktionen(if (zustand.aktiverSpieler == spieler) vorschauZustand else zustand, spieler)

    /** Wertet exakt den Zustand aus, der bereits an die Oberfläche geliefert wurde. */
    fun erlaubteAktionen(
        zustand: SpielZustand,
        spieler: SpielerId,
    ): List<SpielAktion> = engine.erlaubteAktionen(zustand, spieler)

    fun erlaubteAktionenOhneTruppenbewegungen(zustand: SpielZustand, spieler: SpielerId): List<SpielAktion> =
        if (engine is TypisierteAktionsAuswahl) engine.erlaubteAktionenOhneTruppenbewegungen(zustand, spieler)
        else engine.erlaubteAktionen(zustand, spieler).filterNot {
            it is SpielAktion.KriegsEinheitBewegen || it is SpielAktion.KriegsEinheitenBewegen
        }

    @Synchronized
    fun alsGespeichertesSpiel(
        id: Long,
        seed: Long? = null,
        arbeitsbereiche: Map<String, SpielerArbeitsbereichDatensatz> = emptyMap(),
    ): GespeichertesSpiel =
        GespeichertesSpiel(
            id = id,
            startzustand = ablauf.startzustand,
            ereignisse = ablauf.ereignisVerlauf.angewandteEreignisse,
            arbeitsbereiche = if (botFortschritt == BotFortschritt() &&
                zustand.spieler.none { it.steuerung == de.teutonstudio.zentralbank.fachlogik.modell.SpielerSteuerung.BOT }) arbeitsbereiche else
                arbeitsbereiche + ("__bot_laufzeit_v1" to SpielerArbeitsbereichDatensatz(
                    inhalt = kotlinx.serialization.json.Json.encodeToJsonElement(BotFortschritt.serializer(), botFortschritt))),
            seed = seed,
            planungen = planungen,
            einigungen = einigungen,
            planungsRevision = planungsRevision,
            auftraege = auftraege,
            herkunft = herkunft,
        )
}

sealed interface SpielAnwendungsEreignis {
    data class AktionenAkzeptiert(val ergebnis: SpielSchrittErgebnis) : SpielAnwendungsEreignis
    data class AktionAbgelehnt(val meldung: String) : SpielAnwendungsEreignis
}
