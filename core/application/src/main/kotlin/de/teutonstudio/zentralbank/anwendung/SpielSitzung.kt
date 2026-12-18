package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.ablauf.EreignisVerlauf
import de.teutonstudio.zentralbank.fachlogik.ablauf.SpielAblauf
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsMenueAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.AussenhandelsAuswertung
import de.teutonstudio.zentralbank.fachlogik.engine.SpielEngine
import de.teutonstudio.zentralbank.fachlogik.engine.SpielSchrittErgebnis
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.engine.TypisierteAktionsAuswahl
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheUnterschriften
import de.teutonstudio.zentralbank.fachlogik.modell.KontoId
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt
import de.teutonstudio.zentralbank.fachlogik.planung.*
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerSteuerung
import de.teutonstudio.zentralbank.fachlogik.modell.frei
import de.teutonstudio.zentralbank.fachlogik.modell.deckt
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

    @Synchronized
    fun planFuer(spieler: SpielerId): PhasenPlan? {
        val zug = zustand.zugStatus ?: return null
        if (zustand.spielabschnitt != Spielabschnitt.REGULAER || zug.spieler != spieler) return null
        plaene[spieler.wert]?.let { return it }
        val leer = PhasenPlan(spieler, zug.zugId, zug.phase, revision)
        if (!zustand.einzelzug || zug.phase != ZugPhase.Zug) return leer
        val betriebe = zustand.spieler.single { it.id == spieler }.automatik
        if (betriebe.isEmpty()) return leer
        // Genau einmal pro Zug, auch wenn der Spieler danach einzelne Läufe entfernt.
        val start = leer.copy(automatik = betriebe)
        return start.automatischVerarbeiten(wertePlanAus(zustand, start)).also { plaene[spieler.wert] = it }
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
            plan.phase == ZugPhase.Zug || start === zustand -> auswertung.rohstoffeVorPlan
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

    /** Null bei anderen Aktionen. Entwürfe dürfen für die Aktionsliste ohne Freigabe
     * geprüft werden, aber nicht als neue Verträge in den Zugplan gelangen. */
    private fun SpielAktion.anleiheUnterzeichnet(): Boolean? = when (this) {
        is SpielAktion.AnleiheEmittieren -> zeichnung != null
        is SpielAktion.AnleiheAufstocken -> zeichnung != null
        is SpielAktion.AnleiheFreiwilligZurueckkaufen -> unterschriften != null
        is SpielAktion.AnleihenangebotErstellen -> Vertragszeichen.gueltig(verkaeuferZeichen)
        is SpielAktion.AnleihenangebotAnnehmen -> Vertragszeichen.gueltig(kaeuferZeichen)
        else -> null
    }

    private fun SpielAktion.pruefeAnleiheFreigabe(stand: SpielZustand) {
        require(!stand.mk3 || anleiheUnterzeichnet() != false) { "Die Unterschrift für die Anleihe fehlt." }
        if (this is SpielAktion.AnleiheEmittieren) stand.pruefeBotKauf(this)
        if (this is SpielAktion.AnleiheFreiwilligZurueckkaufen && stand.mk3 &&
            stand.spieler.any { it.steuerung == SpielerSteuerung.BOT && anleihe in it.anleihen }) {
            val zusage = stand.botRueckkaufZeichen(anleihe, preis)
            require(zusage != null && unterschriften?.verkaeufer == zusage) { "Der Bot hat dem Rückkauf nicht zugestimmt." }
        }
    }

    /** Benutzereingaben planen; nur explizite Phasenabschlüsse übernehmen Bestandsänderungen. */
    @Synchronized
    fun planungsAktionAnwenden(aktion: SpielAktion) = planungsAktionAnwenden(aktion, null)

    private fun planungsAktionAnwenden(aktion: SpielAktion, bauplan: BauplanZeile?): Result<SpielSchrittErgebnis> = runCatching {
        aktion.pruefeAnleiheFreigabe(if (aktion is SpielAktion.AnleiheFreiwilligZurueckkaufen ||
            aktion is SpielAktion.AnleiheEmittieren) vorschauZustand else zustand)
        if (zustand.spielabschnitt != Spielabschnitt.REGULAER || zustand.zugStatus == null) {
            return@runCatching aktionAnwenden(aktion).getOrThrow()
        }
        val spieler = requireNotNull(zustand.aktiverSpieler)
        val plan = requireNotNull(planFuer(spieler))
        when {
            aktion.istSofortigeVerhandlung() -> {
                val auftrag = if (aktion is SpielAktion.HandelsangebotErstellen &&
                    aktion.spieler == spieler && plan.phase == ZugPhase.Zug) {
                    val gruppe = planAuswertung(spieler)?.verlauf?.bereiche?.firstOrNull {
                        it.ort == plan.auswahl || plan.auswahl in it.standorte
                    }
                    aktion.copy(bereich = gruppe?.ort)
                } else aktion
                if (zustand.mk3 && plan.eintraege.isNotEmpty()) {
                    val probe = engine.anwenden(zustand, auftrag).getOrThrow().zustand
                    pruefeAenderung(probe, plan)
                }
                val ergebnis = aktionAnwenden(auftrag).getOrThrow()
                return@runCatching ergebnis.copy(zustand = vorschauZustand)
            }
            aktion.istAnnahme() -> {
                require((zustand.mk3 && aktion is SpielAktion.HandelsangebotAnnehmen &&
                    zustand.handelsAngebote.singleOrNull { it.id == aktion.angebot }?.mindestabnahme != null) ||
                    vereinbarungen.none { it.status == EinigungsStatus.AUSSTEHEND && gleicheEinigung(it.aktion, aktion) }) {
                    "Für dieses Angebot liegt bereits eine ausstehende Einigung vor."
                }
                val beteiligte = beteiligte(aktion)
                val eintrag = PlanEintrag(UUID.randomUUID().toString(), aktion, UUID.randomUUID().toString(), fest = zustand.mk3, bereich = plan.auswahl)
                val neu = plan.copy(eintraege = plan.eintraege + eintrag)
                // Die Annahme wird auf der vollständigen Planung geprüft, führt aber noch nichts aus.
                val pruefung = wertePlanAus(zustand, neu)
                require(pruefung.konflikte.none { it.eintragId.isEmpty() || it.eintragId == eintrag.id }) {
                    pruefung.konflikte.firstOrNull { it.eintragId.isEmpty() || it.eintragId == eintrag.id }?.meldung.orEmpty()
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
                        is SpielAktion.ProzugVariantenSchritt.Verarbeiten -> SpielAktion.VerarbeitungAusfuehren(plan.zugId, schritt.feld, 1, schritt.zutat)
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
                    (plan.phase != ZugPhase.Prozug && aktion == SpielAktion.ZugBeenden)) { "Der Abschluss passt nicht zur aktuellen Phase." }
                val pruefung = requireNotNull(planAuswertung(spieler))
                require(pruefung.konflikte.isEmpty()) { pruefung.konflikte.joinToString(" ") { it.meldung } }
                require(pruefung.verlauf?.sperren.isNullOrEmpty()) { pruefung.verlauf?.sperren.orEmpty().joinToString(" ") }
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
                val eintrag = PlanEintrag(UUID.randomUUID().toString(), aktion, bereich = plan.auswahl, bauplan = bauplan,
                    fest = aktion.anleiheUnterzeichnet() == true)
                val neu = plan.copy(eintraege = plan.eintraege + eintrag)
                val pruefung = wertePlanAus(zustand, neu)
                require(pruefung.konflikte.none { it.eintragId.isEmpty() || it.eintragId == eintrag.id }) {
                    pruefung.konflikte.firstOrNull { it.eintragId.isEmpty() || it.eintragId == eintrag.id }?.meldung.orEmpty()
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
        val unterzeichnet = when (ereignis) {
            is SpielEreignis.AnleiheGekauft -> ereignis.unterschriften != null
            is SpielEreignis.AnleiheVerkauft -> ereignis.unterschriften != null
            else -> false
        }
        require(!zustand.mk3 || unterzeichnet) { "Die Unterschriften für den Anleihenvertrag fehlen." }
        if (ereignis is SpielEreignis.AnleiheVerkauft) vorschauZustand.pruefeBotKauf(ereignis)
        val eintrag = PlanEintrag(UUID.randomUUID().toString(), legacyEreignis = ereignis, fest = unterzeichnet)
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

    fun planungsAktionenAnwenden(aktionen: List<SpielAktion>) = stapelAnwenden(aktionen, null)

    /** Die Reihenfolge bleibt auch beim Entfernen einzelner Streckenabschnitte nachvollziehbar. */
    fun bauplanAnwenden(vorhaben: List<List<SpielAktion>>, importe: List<SpielAktion> = emptyList()): Result<SpielSchrittErgebnis> {
        val id = UUID.randomUUID().toString()
        val zeilen = buildList {
            repeat(importe.size) { add(BauplanZeile(id, 0)) }
            vorhaben.forEachIndexed { index, auftraege ->
                auftraege.indices.forEach { teil ->
                    add(BauplanZeile(id, index + 1, if (auftraege.size > 1) teil + 1 else null))
                }
            }
        }
        return stapelAnwenden(importe + vorhaben.flatten(), zeilen)
    }

    @Synchronized
    private fun stapelAnwenden(aktionen: List<SpielAktion>, zeilen: List<BauplanZeile>?): Result<SpielSchrittErgebnis> = runCatching {
        if (zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL) return@runCatching aktionenAtomarAnwenden(aktionen).getOrThrow()
        require(aktionen.isNotEmpty() && aktionen.none { it.istPhasenSteuerung() || it.istSofortigeVerhandlung() || it.istAnnahme() }) {
            "Ein Planungsstapel darf nur gewöhnliche Planschritte enthalten."
        }
        // Ein gemeinsamer Prüflauf statt jeder immer längeren Teilfolge. Sonderaktionen
        // mit eigener Freigabe und Vertragslogik bleiben im bisherigen Einzelpfad.
        if (zustand.einzelzug && zustand.zugStatus?.phase == ZugPhase.Zug && aktionen.all {
                it is SpielAktion.SchieneBauen || it is SpielAktion.BelegungAbreissen ||
                    it is SpielAktion.EckGebaeudeBauen || it is SpielAktion.EckGebaeudeAufwerten ||
                    it is SpielAktion.FrachtschiffBauen || it is SpielAktion.SeewegEinrichten ||
                    it is SpielAktion.SeewegEntfernen || it is SpielAktion.AnlageErrichten ||
                    it is SpielAktion.VerarbeitungAusfuehren || it is SpielAktion.Offshore ||
                    it is SpielAktion.MitAuslandHandeln
            }) {
            val spieler = requireNotNull(zustand.aktiverSpieler)
            val plan = requireNotNull(planFuer(spieler))
            val neu = aktionen.mapIndexed { i, a ->
                PlanEintrag(UUID.randomUUID().toString(), a, bereich = plan.auswahl, bauplan = zeilen?.get(i))
            }
            val gesamt = plan.copy(eintraege = plan.eintraege + neu)
            val pruefung = wertePlanAus(zustand, gesamt)
            val ids = neu.mapTo(hashSetOf()) { it.id }
            val fehler = pruefung.konflikte.firstOrNull { it.eintragId.isEmpty() || it.eintragId in ids }
            if (fehler != null) throw IllegalArgumentException(fehler.meldung)
            plaene[spieler.wert] = gesamt
            planungsRevision += neu.size
            _zustand.value = pruefung.vorschau
            return@runCatching SpielSchrittErgebnis(pruefung.vorschau, emptyList())
        }
        val vorher = planungen
        val revisionVorher = planungsRevision
        try {
            aktionen.mapIndexed { i, aktion -> planungsAktionAnwenden(aktion, zeilen?.get(i)).getOrThrow() }.last()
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
            if (index < 0 || plan.eintraege[index].fest || plan.eintraege[index].einigungId != null || plan.eintraege[index].aktion == null) return emptyList()
            Triple(basis, plan, index)
        }
        // Nur den Snapshot erfassen, nicht die ganze Vorschau unter der Sitzungssperre berechnen.
        val basis = PhasenPlanAuswertung.auswerten(grundzustand, plan.copy(eintraege = plan.eintraege.take(index)), engine).vorschau
        val alternativen = if (plan.phase == ZugPhase.Zug &&
            id in wertePlanAus(grundzustand, plan, false).verlauf?.geschuetzt.orEmpty()) {
            listOf(SpielAktion.SchieneBauen::class, SpielAktion.SeewegEinrichten::class).flatMap { klasse ->
                if (engine is TypisierteAktionsAuswahl) engine.erlaubteAktionenVomTyp(basis, spieler, klasse)
                else engine.erlaubteAktionen(basis, spieler).filter { it::class == klasse }
            }.filterNot { it == plan.eintraege[index].aktion }
        } else when (val aktion = requireNotNull(plan.eintraege[index].aktion)) {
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
        require(!alt.fest) { "Ein unterschriebener Vertrag bleibt verbindlich." }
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

    /** Beim Bearbeiten kann sich die bereits gehandelte Menge oder der Hafen ändern.
     * Neue Kaufaufträge prüft die Engine weiterhin gegen den angezeigten Preis. */
    private fun PhasenPlan.mitAktuellenHafenpreisen(ab: Int, basis: SpielZustand = zustand): PhasenPlan {
        val liste = eintraege.toMutableList()
        for (index in ab until liste.size) {
            val eintrag = liste[index]
            if (!eintrag.geplant) continue
            val handel = eintrag.aktion as? SpielAktion.MitAuslandHandeln ?: continue
            val davor = copy(eintraege = liste.take(index), auswahl = eintrag.bereich)
            val stand = wertePlanAus(basis, davor, cacheErgebnis = false).vorschau
            // Ohne Hafen bleibt der Schritt als Konflikt sichtbar, bis der Spieler ihn
            // ausplant oder die Versorgung wieder einschaltet.
            if (AussenhandelsAuswertung.hafenpunkte(stand, handel.spieler) == 0) continue
            val preis = AussenhandelsAuswertung.gesamtpreis(stand, handel.spieler,
                handel.rohstoff, handel.menge, handel.art)
            liste[index] = eintrag.copy(aktion = handel.copy(preis = preis))
        }
        return copy(eintraege = liste)
    }

    @Synchronized
    fun planEintragAendern(spieler: SpielerId, id: String, ersatz: SpielAktion? = null): Result<Unit> = runCatching {
        val plan = requireNotNull(planFuer(spieler)) { "Keine aktive Planung für diesen Spieler." }
        val alt = requireNotNull(plan.eintraege.singleOrNull { it.id == id }) { "Der Planschritt existiert nicht mehr." }
        ersatz?.anleiheUnterzeichnet()?.let { signiert ->
            require(!zustand.mk3 && !signiert) { "Bitte die geänderte Anleihe erneut unterzeichnen." }
        }
        require(ersatz == null || (!ersatz.istPhasenSteuerung() && !ersatz.istSofortigeVerhandlung() && !ersatz.istAnnahme())) {
            "Diese Aktion ist kein bearbeitbarer Planschritt."
        }
        require(alt.einigungId == null || ersatz == null) { "Einigungen können aufgehoben, aber nicht einseitig geändert werden." }
        require(!alt.fest) { "Ein unterschriebener Vertrag bleibt verbindlich." }
        require(id !in planAuswertung(spieler)?.verlauf?.geschuetzt.orEmpty()) { "Verbindung ersetzen oder Bereichsplan zurücksetzen." }
        val neu = plan.copy(eintraege = plan.eintraege.mapNotNull {
            if (it.id != id) it else ersatz?.let { aktion -> it.copy(aktion = aktion, legacyEreignis = null, automatisch = false) }
        }).mitAktuellenHafenpreisen(plan.eintraege.indexOf(alt))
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
        require(id !in planAuswertung(spieler)?.verlauf?.geschuetzt.orEmpty()) { "Die Verbindung ist geschützt." }
        liste.add(ziel, liste.removeAt(index))
        val neu = plan.copy(eintraege = liste).mitAktuellenHafenpreisen(minOf(index, ziel))
        pruefeAenderung(zustand, neu)
        plaene[spieler.wert] = neu
        planungsRevision++
        _zustand.value = vorschauZustand
    }

    /** Bots bearbeiten offene Versorgungsbedarfe nacheinander und kehren danach zum Hauptbereich zurück. */
    @Synchronized
    fun versorgungsbereichWaehlen(): Boolean {
        val spieler = zustand.aktiverSpieler ?: return false
        val plan = planFuer(spieler) ?: return false
        if (plan.phase != ZugPhase.Zug) return false
        val bereiche = planAuswertung(spieler)?.verlauf?.bereiche ?: return false
        val ort = bereiche.firstOrNull { bereich -> bereich.ende.rohstoffe.values.any { it < 0 } }?.ort
        if (ort == plan.auswahl) return false
        bereichAendern(spieler, Bereichsauftrag(Bereichsauftrag.Art.WAEHLEN, ort)).getOrThrow()
        return true
    }

    @Synchronized
    fun bereichAendern(spieler: SpielerId, auftrag: Bereichsauftrag): Result<Unit> = runCatching {
        val inhaber = requireNotNull(zustand.aktiverSpieler)
        require(spieler == inhaber || auftrag.art == Bereichsauftrag.Art.GEGENZEICHNEN ||
            auftrag.art == Bereichsauftrag.Art.ABBRECHEN) { "Die Planung gehört einem anderen Spieler." }
        val alt = requireNotNull(planFuer(inhaber))
        val verlauf = requireNotNull(planAuswertung(inhaber)?.verlauf)
        require(alt.phase == ZugPhase.Zug)
        val neu = when (auftrag.art) {
            Bereichsauftrag.Art.RUECKABWICKLUNG, Bereichsauftrag.Art.GEGENZEICHNEN, Bereichsauftrag.Art.ABBRECHEN ->
                rueckabwicklung(alt, verlauf, spieler, auftrag)
            Bereichsauftrag.Art.EINPLANEN, Bereichsauftrag.Art.AUSPLANEN -> {
                val aktiv = auftrag.art == Bereichsauftrag.Art.EINPLANEN
                val ort = auftrag.ort
                val geaendert = if (ort != null) {
                    val pflicht = verlauf.bereiche.firstNotNullOfOrNull { b -> b.pflichten.find { it.id.ecke == ort } }
                    require(auftrag.schritte.isEmpty() && pflicht != null) {
                        "Für diesen Standort ist keine Instandhaltung eingetragen."
                    }
                    val plan = alt.copy(unversorgt = if (aktiv) alt.unversorgt - ort else alt.unversorgt + ort)
                    if (pflicht.typ.frachterLiegeplaetze > 0) plan.mitAktuellenHafenpreisen(0) else plan
                } else {
                    val auswahl = alt.eintraege.filter { it.id in auftrag.schritte }
                    require(auswahl.isNotEmpty() && auswahl.size == auftrag.schritte.size) { "Unbekannter Planschritt." }
                    require(auswahl.none { it.fest || it.einigungId != null }) { "Ein Vertrag bleibt verbindlich." }
                    val liste = alt.eintraege.map { if (it.id in auftrag.schritte) it.copy(geplant = aktiv) else it }
                    alt.copy(eintraege = liste).mitAktuellenHafenpreisen(liste.indexOfFirst { it.id in auftrag.schritte })
                }
                pruefeFesteSchritte(zustand, geaendert)
                geaendert
            }
            Bereichsauftrag.Art.AUTOMATIK_AN, Bereichsauftrag.Art.AUTOMATIK_AUS -> {
                val betrieb = requireNotNull(auftrag.betrieb)
                require(verlauf.bereiche.any { gebiet -> gebiet.laufgrenzen.any {
                    it.feld == betrieb.feld && it.typ == betrieb.typ
                } }) { "Dieser Betrieb ist nicht verfügbar." }
                val geaendert = if (auftrag.art == Bereichsauftrag.Art.AUTOMATIK_AN) {
                    alt.copy(automatik = alt.automatik + betrieb).automatischVerarbeiten(
                        requireNotNull(planAuswertung(spieler)), setOf(betrieb))
                } else alt.copy(automatik = alt.automatik - betrieb, eintraege = alt.eintraege.filterNot {
                    it.automatisch && (it.aktion as? SpielAktion.VerarbeitungAusfuehren)?.feld == betrieb.feld
                })
                pruefeAenderung(zustand, geaendert)
                geaendert
            }
            Bereichsauftrag.Art.WAEHLEN -> {
                require(verlauf.bereiche.any { it.ort == auftrag.ort }) { "Der Bereich ist nicht mehr verfügbar." }
                alt.copy(auswahl = auftrag.ort)
            }
            Bereichsauftrag.Art.AUFLOESEN, Bereichsauftrag.Art.ERSETZEN -> {
                require(auftrag.schritte.isNotEmpty() && verlauf.geschuetzt.containsAll(auftrag.schritte))
                val gruppe = verlauf.bereiche.single { it.schritte.keys.containsAll(auftrag.schritte) }
                if (auftrag.art == Bereichsauftrag.Art.AUFLOESEN) {
                    alt.copy(eintraege = alt.eintraege.filter { it.fest || it.id !in gruppe.schritte }, auswahl = null)
                } else {
                    require(auftrag.ersatz.isNotEmpty() && auftrag.ersatz.all {
                        when (it) {
                            is SpielAktion.SchieneBauen -> it.spieler == spieler
                            is SpielAktion.SeewegEinrichten -> it.spieler == spieler
                            is SpielAktion.FrachtschiffBauen -> it.spieler == spieler
                            else -> false
                        }
                    }) { "Nur eigene Schienen und Frachtschiffverbindungen sind als Ersatz zulässig." }
                    val index = alt.eintraege.indexOfFirst { it.id in auftrag.schritte }
                    val liste = alt.eintraege.filterNot { it.id in auftrag.schritte }.toMutableList()
                    liste.addAll(index, auftrag.ersatz.map { PlanEintrag(UUID.randomUUID().toString(), it, bereich = gruppe.ort) })
                    val probe = alt.copy(eintraege = liste)
                    val test = wertePlanAus(zustand, probe, false)
                    require(test.konflikte.isEmpty()) { test.konflikte.first().meldung }
                    require(test.verlauf?.bereiche?.any { it.standorte.containsAll(gruppe.standorte) } == true) {
                        "Der Ersatz verbindet nicht alle bisherigen Standorte."
                    }
                    probe
                }
            }
        }
        plaene[inhaber.wert] = neu
        planungsRevision++
        _zustand.value = vorschauZustand
    }

    /** Abhängige freie Schritte dürfen bis zur Korrektur den Abschluss sperren. */
    private fun pruefeFesteSchritte(basis: SpielZustand, plan: PhasenPlan) {
        val festeIds = plan.eintraege.filter { it.fest }.mapTo(hashSetOf()) { it.id }
        wertePlanAus(basis, plan).konflikte.firstOrNull {
            it.eintragId.isEmpty() || it.eintragId in festeIds
        }?.let { error(it.meldung) }
    }

    private fun rueckabwicklung(
        plan: PhasenPlan, verlauf: PlanVerlauf, spieler: SpielerId, auftrag: Bereichsauftrag,
    ): PhasenPlan {
        val id = auftrag.schritte.single()
        val eintrag = plan.eintraege.single { it.id == id && it.fest }
        val offen = plan.rueckabwicklungen.singleOrNull { it.schritt == id && !it.fertig }
        val rest = plan.rueckabwicklungen.filterNot { it.schritt == id }
        if (auftrag.art == Bereichsauftrag.Art.ABBRECHEN) {
            require(offen != null && (spieler == offen.antragsteller || spieler == offen.gegenpartei))
            return plan.copy(rueckabwicklungen = rest)
        }
        val entwurf = requireNotNull(verlauf.vertraege.singleOrNull { it.schritt == id }) {
            "Ein Rückabwicklungsvertrag erfordert zwei Vertragsparteien."
        }
        val zeichen = auftrag.unterschrift.orEmpty().trim()
        require(Vertragszeichen.gueltig(zeichen)) { "Die Unterschrift fehlt." }
        val vertrag = if (auftrag.art == Bereichsauftrag.Art.RUECKABWICKLUNG) {
            require(offen == null && spieler == entwurf.antragsteller)
            // Bank und Bots geben noch nicht gebuchte Geschäfte mit ihrem eigenen Zeichen frei.
            val partner = zustand.spieler.singleOrNull { it.id == entwurf.gegenpartei }
            val antwort = when {
                entwurf.partner == KontoId.Bank -> AnleiheUnterschriften.BANK
                partner?.steuerung == SpielerSteuerung.BOT -> partner.botZeichen()
                else -> ""
            }
            entwurf.copy(unterschrift = zeichen, gegenzeichnung = antwort)
        } else {
            require(offen != null && spieler == offen.gegenpartei && spieler != offen.antragsteller) {
                "Nur die andere Vertragspartei darf gegenzeichnen."
            }
            require(offen.copy(unterschrift = "") == entwurf) { "Der Vertrag hat sich geändert. Bitte neu anfragen." }
            offen.copy(gegenzeichnung = zeichen)
        }
        val neu = plan.copy(rueckabwicklungen = rest + vertrag)
        if (!vertrag.fertig) return neu

        // Die Annahme war nur geplant, das Angebot selbst ist bereits verbindlich reserviert.
        val freigabe = when (val a = eintrag.aktion) {
            is SpielAktion.HandelsangebotAnnehmen -> zustand.handelsAngebote.single { it.id == a.angebot }
                .takeIf { it.mindestabnahme == null }?.let { SpielEreignis.HandelsangebotZurueckgezogen(it.id, it.anbieter) }
            is SpielAktion.AnleihenangebotAnnehmen -> zustand.anleihenAngebote.single { it.id == a.angebot }
                .let { SpielEreignis.AnleihenangebotZurueckgezogen(it.id, it.anbieter) }
            else -> null
        }
        val basis = freigabe?.let { SpielRegelwerk.wendeAn(zustand, it).getOrThrow() } ?: zustand
        // „Gesamten Rest kaufen“ bezieht sich auf den Rest bei Unterzeichnung.
        // Beim Wegfall eines früheren Teilkaufs darf dieser Rest nicht mitwachsen.
        val entfernen = eintrag.aktion as? SpielAktion.HandelsangebotAnnehmen
        val verbleibend = (neu.eintraege - eintrag).map { e ->
            val kauf = e.aktion as? SpielAktion.HandelsangebotAnnehmen
            if (vertrag.teilbeleg == null || kauf == null || kauf.angebot != entfernen?.angebot ||
                kauf.teilmenge != null) return@map e
            val beleg = vorschauZustand.handelsbelege.single { it.nummer == e.einigungId }
            e.copy(aktion = kauf.copy(teilmenge = beleg.leistung.angeboteneRohstoffe.values.single()))
        }
        val ohne = neu.copy(eintraege = verbleibend).mitAktuellenHafenpreisen(plan.eintraege.indexOf(eintrag), basis)
        pruefeFesteSchritte(basis, ohne)
        freigabe?.let { ablauf.ereignisAnwenden(it).getOrThrow() }
        eintrag.einigungId?.let { nummer -> vereinbarungen.replaceAll {
            if (it.id == nummer && it.status == EinigungsStatus.AUSSTEHEND)
                it.copy(status = EinigungsStatus.AUFGEHOBEN) else it
        } }
        return ohne
    }

    @Synchronized
    fun planZuruecksetzen(spieler: SpielerId): Result<Unit> = runCatching {
        val plan = requireNotNull(planFuer(spieler)) { "Keine aktive Planung für diesen Spieler." }
        if (plan.phase == ZugPhase.Zug) {
            val auswertung = requireNotNull(planAuswertung(spieler))
            val bereiche = auswertung.verlauf?.bereiche.orEmpty()
            val aktiv = bereiche.firstOrNull { it.ort == plan.auswahl || plan.auswahl in it.standorte } ?: bereiche.firstOrNull()
            val andere = bereiche.filterNot { it == aktiv }.flatMap { it.schritte.keys }.toSet()
            plaene[spieler.wert] = plan.copy(eintraege = plan.eintraege.filter { it.fest || it.id in andere }, auswahl = aktiv?.ort)
            planungsRevision++
            _zustand.value = vorschauZustand
            return@runCatching
        }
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
    fun bankzinsen() = ablauf.bankzinsen()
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
                aktion.pruefeAnleiheFreigabe(pruefzustand)
                val schritt = engine.anwenden(pruefzustand, aktion).getOrThrow()
                pruefzustand = schritt.zustand
                addAll(schritt.ereignisse)
                if (aktion is SpielAktion.HandelsangebotErstellen && pruefzustand.mk3) {
                    val angebot = pruefzustand.handelsAngebote.last()
                    val an = angebot.empfaenger
                    if (an != null && pruefzustand.spieler.any { it.id == an && it.steuerung == SpielerSteuerung.MENSCH }) {
                        // Nach Freigabe der alten Reservierung auch schon feste Planposten einrechnen.
                        val plan = pruefzustand.aktiverSpieler?.let { plaene[it.wert] }
                        val sicht = if (plan == null) pruefzustand else wertePlanAus(pruefzustand, plan).vorschau
                        if (!sicht.frei(an).deckt(angebot)) {
                            val ablehnung = engine.anwenden(pruefzustand,
                                SpielAktion.HandelsangebotAblehnen(an, angebot.id)).getOrThrow()
                            pruefzustand = ablehnung.zustand
                            addAll(ablehnung.ereignisse)
                        }
                    }
                }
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
            engineVersion = zustand.regelVersion,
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
