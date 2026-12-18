package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.regelwerk.KartenRegelwerk
import de.teutonstudio.zentralbank.fachlogik.modell.Oelauftrag
import de.teutonstudio.zentralbank.fachlogik.modell.Seeanschluss
import de.teutonstudio.zentralbank.fachlogik.modell.bohrinselgruppen
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilArt
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.BauwerkZustand
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.FeldAnlage
import de.teutonstudio.zentralbank.fachlogik.modell.FrachtRichtung
import de.teutonstudio.zentralbank.fachlogik.modell.Friedensvertrag
import de.teutonstudio.zentralbank.fachlogik.modell.FriedensvertragId
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.HandelsAngebotStatus
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsEinheitTyp
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsSeite
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spielkarte
import de.teutonstudio.zentralbank.fachlogik.modell.benachbarteEcken
import de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.fachlogik.modell.frei
import de.teutonstudio.zentralbank.fachlogik.modell.VorkommensArt
import de.teutonstudio.zentralbank.fachlogik.modell.angrenzendeFelder
import de.teutonstudio.zentralbank.fachlogik.modell.benachbarteKartenkanten
import de.teutonstudio.zentralbank.fachlogik.modell.ecken
import de.teutonstudio.zentralbank.fachlogik.modell.bauKosten
import de.teutonstudio.zentralbank.fachlogik.modell.istTeichfeld
import de.teutonstudio.zentralbank.fachlogik.modell.kanten
import java.util.concurrent.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.reflect.KClass

@Serializable
data class AktionsRaum(
    val spieler: SpielerId,
    val aktionen: List<SpielAktion>,
    val aktionsSchemaVersion: Int = AKTUELLE_AKTIONS_SCHEMA_VERSION,
)

const val AKTUELLE_AKTIONS_SCHEMA_VERSION = 3

object AktionsAuswertung {
    private val aktionsSerializer = SpielAktion.serializer()
    private val sortierJson = Json {
        classDiscriminator = "art"
        encodeDefaults = true
    }

    /** Gruppenbewegungen enthalten je Stapel und Ziel eine maximal bezahlbare Auswahl.
     * Fahrtziele einer frei gewählten Teilgruppe liefert [AktionsMenueAuswertung.legaleBewegungen]. */
    fun erlaubteAktionen(
        zustand: SpielZustand,
        spieler: SpielerId,
        vorauswahl: (SpielAktion) -> Boolean = { true },
    ): AktionsRaum = erlaubteAktionenIntern(zustand, spieler, null, true, vorauswahl)

    fun erlaubteAktionenVomTyp(
        zustand: SpielZustand,
        spieler: SpielerId,
        typ: KClass<out SpielAktion>,
    ): AktionsRaum = erlaubteAktionenIntern(zustand, spieler, typ, true) { true }

    /** Bewegungen werden separat für eine konkrete Einheitenauswahl geprüft. */
    fun erlaubteAktionenOhneTruppenbewegungen(zustand: SpielZustand, spieler: SpielerId): AktionsRaum =
        erlaubteAktionenIntern(zustand, spieler, null, false) { true }

    private fun erlaubteAktionenIntern(
        zustand: SpielZustand,
        spieler: SpielerId,
        typ: KClass<out SpielAktion>?,
        mitBewegungen: Boolean,
        vorauswahl: (SpielAktion) -> Boolean,
    ): AktionsRaum {
        if (
            zustand.ergebnis != null ||
            spieler in zustand.ausgeschiedeneSpieler
        ) return AktionsRaum(spieler = spieler, aktionen = emptyList())

        // Handel ist absichtlich nicht an den aktiven Zug gebunden. Alle anderen
        // Entscheidungen werden weiterhin nur für den aktiven Spieler angeboten.
        if (zustand.aktiverSpieler != spieler) {
            return AktionsRaum(
                spieler = spieler,
                aktionen = zulassigeAktionen(zustand, (handelsAktionen(zustand, spieler) +
                    konfliktAktionen(zustand, spieler).filter {
                        it is SpielAktion.FriedensvertragAnnehmen ||
                            it is SpielAktion.WaffenstillstandAnbieten || it is SpielAktion.FriedensvertragVorschlagen
                    } + WaffenstillstandsAuswertung.antworten(zustand, spieler)).filter { (typ == null || it::class == typ) && vorauswahl(it) }),
            )
        }

        val zug = zustand.zugStatus
        if (zustand.spielabschnitt == Spielabschnitt.REGULAER && zug?.phase == ZugPhase.Zug &&
            zustand.entwurf == null && !zug.prozug.erfolgreichAbgeschlossen) {
            val plan = de.teutonstudio.zentralbank.fachlogik.planung.PhasenPlan(spieler, zug.zugId, zug.phase, 0)
            val stand = de.teutonstudio.zentralbank.fachlogik.planung.Einzelzug.auswerten(
                zustand, plan, StandardSpielEngine(false)).vorschau
            if (stand.entwurf == null) return AktionsRaum(spieler, emptyList())
            return erlaubteAktionenIntern(stand, spieler, typ, mitBewegungen, vorauswahl)
        }
        val kandidaten = if (zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL) {
            rundeNullAktionen(zustand, spieler)
        } else {
            regulaereAktionen(zustand, spieler, typ, mitBewegungen)
        }
        return AktionsRaum(spieler = spieler, aktionen = zulassigeAktionen(zustand,
            kandidaten.filter { (typ == null || it::class == typ) && vorauswahl(it) }))
    }

    private fun zulassigeAktionen(
        zustand: SpielZustand,
        kandidaten: List<SpielAktion>,
    ): List<SpielAktion> {
        if (kandidaten.isEmpty()) return emptyList()
        val pruefe = StandardSpielEngine().aktionsPruefer(zustand)
        return kandidaten
            .filter { kannKartenbauBezahlen(zustand, it) }
            .distinct()
            .filter { aktion -> pruefe(aktion.zurAnleihePruefung(zustand)).isSuccess }
            .let(::sortierteKandidaten)
    }

    // JSON-Schlüssel einmal pro Eintrag erzeugen, nicht bei jedem Sortiervergleich.
    internal fun sortierteKandidaten(
        kandidaten: List<SpielAktion>,
        schluessel: (SpielAktion) -> String = ::aktionsSchluessel,
    ): List<SpielAktion> = kandidaten.map { schluessel(it) to it }
        .sortedBy { it.first }
        .map { it.second }

    private fun kannKartenbauBezahlen(zustand: SpielZustand, aktion: SpielAktion): Boolean {
        // Runde 0 verwendet Startbauteile statt der regulären Rohstoffkosten.
        if (zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL || zustand.freiePlanung()) return true
        fun kosten(typ: EckGebaeudeTyp): Map<Rohstoff, Int> = when (typ) {
            EckGebaeudeTyp.HAUPTBAHNHOF -> BauteilTyp.HAUPTBAHNHOF.kosten
            EckGebaeudeTyp.BAHNHOF -> BauteilTyp.BAHNHOF.kosten
            EckGebaeudeTyp.GROSSBAHNHOF -> BauteilTyp.GROSSBAHNHOF.kosten
            EckGebaeudeTyp.HAFEN -> BauteilTyp.HAFEN.kosten
            EckGebaeudeTyp.GROSSHAFEN -> BauteilTyp.GROSSHAFEN.kosten
        }
        val (spieler, bedarf) = when (aktion) {
            is SpielAktion.EckGebaeudeBauen -> aktion.spieler to kosten(aktion.typ)
            is SpielAktion.EckGebaeudeAufwerten -> aktion.spieler to kosten(aktion.zu)
            is SpielAktion.SchieneBauen -> aktion.spieler to BauteilTyp.EISENBAHNLINIE.kosten
            is SpielAktion.FrachtschiffBauen -> aktion.spieler to BauteilTyp.FRACHTSCHIFF.kosten
            is SpielAktion.SeewegEinrichten -> aktion.spieler to
                if (zustand.mk3) emptyMap() else BauteilTyp.FRACHTSCHIFF.kosten
            is SpielAktion.AnlageErrichten -> aktion.spieler to when (val anlage = aktion.anlage) {
                FeldAnlage.Geschaeftsbank -> BauteilTyp.GESCHAEFTSBANK.kosten
                is FeldAnlage.Wirtschaftsregion -> anlage.bauteil.kosten
                is FeldAnlage.Abbaueinheit -> emptyMap()
            }
            is SpielAktion.KriegsEinheitBauen -> aktion.spieler to aktion.typ.bauKosten()
            else -> return true
        }
        val bestand = zustand.spieler.firstOrNull { it.id == spieler } ?: return false
        return rohstoffeVorhanden(bestand.rohstoffe, bedarf)
    }

    private fun SpielZustand.freiePlanung() = entwurf != null &&
        spieler.first { it.id == aktiverSpieler }.steuerung == de.teutonstudio.zentralbank.fachlogik.modell.SpielerSteuerung.MENSCH

    private fun rohstoffeVorhanden(bestand: Map<Rohstoff, Int>, bedarf: Map<Rohstoff, Int>): Boolean =
        bedarf.all { (rohstoff, menge) -> bestand.getOrDefault(rohstoff, 0) >= menge }

    fun aktionsSchluessel(aktion: SpielAktion): String =
        sortierJson.encodeToString(aktionsSerializer, aktion)

    private fun lagerUeberschussAktionen(
        zustand: SpielZustand,
        spieler: SpielerId,
        ueberschuesse: List<LagerUeberschuss>,
    ): List<SpielAktion> = buildList {
        for (ueberschuss in ueberschuesse) {
            var offen = ueberschuss.menge
            val export = mutableMapOf<Rohstoff, Int>()
            val entsorgen = mutableMapOf<Rohstoff, Int>()
            for (art in Rohstoff.entries) {
                val menge = minOf(offen, ueberschuss.bestand.getOrDefault(art, 0))
                if (menge <= 0) continue
                val preis = if (ueberschuss.standort == null)
                    LagerAuswertung.moeglicherExport(zustand, spieler, art, menge) else null
                (if (preis != null) export else entsorgen)[art] = menge
                offen -= menge
            }
            add(SpielAktion.LagerAktion.UeberschussBehandeln(spieler, ueberschuss.standort, export, entsorgen))
        }
    }

    private fun regulaereAktionen(
        zustand: SpielZustand,
        spieler: SpielerId,
        typ: KClass<out SpielAktion>?,
        mitBewegungen: Boolean,
    ): List<SpielAktion> {
        val zug = zustand.zugStatus ?: return emptyList()
        if (zug.spieler != spieler) return emptyList()
        if (!zug.prozug.begonnen) {
            return listOf(SpielAktion.ProzugBeginnen(zug.zugId)) + handelsAktionen(zustand, spieler) +
                WaffenstillstandsAuswertung.antworten(zustand, spieler)
        }
        if (zug.phase == ZugPhase.Prozug && !zustand.dualzugRegelnAktiv && typ == SpielAktion.AnlageErrichten::class) {
            return lagerbauKandidaten(zustand, spieler)
        }
        if (typ == SpielAktion.AnlageErrichten::class) {
            return anlagenKandidaten(zustand, spieler)
        }
        if (zug.phase != ZugPhase.Prozug && typ == SpielAktion.VerarbeitungAusfuehren::class) {
            return epizugVerarbeitungsAktionen(zustand, spieler)
        }
        val gemeinsameAktionen = handelsAktionen(zustand, spieler) +
            ressourcenTransferAktionen(zustand, spieler) + WaffenstillstandsAuswertung.antworten(zustand, spieler)
        return when (zug.phase) {
            ZugPhase.Prozug -> {
                val plan = ProzugAuswertung.plan(zustand, mitVarianten = false)
                val zahlungsplan = ZahlungsfaehigkeitsAuswertung.plan(zustand, spieler)
                buildList {
                    plan?.produktionsStandorte
                        ?.filter { it.verbleibendeLaeufe > 0 && it.mitBestandMoeglicheLaeufe > 0 }
                        ?.forEach { standort ->
                            add(SpielAktion.VerarbeitungAusfuehren(zug.zugId, standort.standort.feld, zutat = standort.zutat))
                        }
                    zug.prozug.verwaltungsVerpflichtungen
                        .filter { it.id !in zug.prozug.versorgteStandorte }
                        .forEach { add(SpielAktion.VerwaltungsstandortVersorgen(zug.zugId, it.id.ecke)) }
                    zug.prozug.verbindlichkeiten
                        .filter { it.id !in zug.prozug.beglicheneVerbindlichkeiten }
                        .forEach { add(SpielAktion.VerbindlichkeitBegleichen(zug.zugId, it.id)) }
                    if (plan?.kannErfolgreichAbschliessen == true) {
                        add(SpielAktion.ProzugAbschliessen(zug.zugId))
                    }
                    addAll(gemeinsameAktionen)
                    if (zustand.dualzugRegelnAktiv && (typ == null || typ in zivileBauTypen)) {
                        addAll(kartenAktionen(zustand, spieler, typ, mitBewegungen = false, nurZivilerBau = true))
                    }
                    if (zustand.dualzugRegelnAktiv && zustand.zonenwirtschaftAktiv &&
                        (typ == null || typ == SpielAktion.Offshore.BohrinselBauen::class)
                    ) addAll(bohrinselBauAktionen(zustand, spieler))
                    if (zustand.lagerwirtschaft != null) {
                        val ueberschuesse = LagerAuswertung.ueberschuesse(zustand, spieler)
                        if (!zustand.dualzugRegelnAktiv && ueberschuesse.isNotEmpty()) addAll(lagerbauKandidaten(zustand, spieler))
                        addAll(lagerUeberschussAktionen(zustand, spieler, ueberschuesse))
                        if (!zustand.dualzugRegelnAktiv && zustand.lagerwirtschaft.offeneBeute.any { it.spieler == spieler }) {
                            addAll(kartenAktionen(zustand, spieler, SpielAktion.SchieneBauen::class, false))
                            zustand.lagerwirtschaft.offeneBeute.filter { it.spieler == spieler }.forEach {
                                add(SpielAktion.VerwaltungsruineReparieren(spieler, it.standort))
                            }
                        }
                    }
                    addAll(
                        anleihenAktionen(
                            zustand,
                            spieler,
                            emissionErlaubt = zahlungsplan.anleiheMoeglich,
                            aufstockungErlaubt = zahlungsplan.aufstockungMoeglich,
                        ),
                    )
                    addAll(konfliktRettungsAktionen(zustand, spieler))
                    if (zahlungsplan.automatischeAbwicklungNoetig) {
                        add(SpielAktion.ZahlungsunfaehigkeitFeststellen(spieler, zug.zugId))
                    }
                }
            }
            ZugPhase.Zug, ZugPhase.Epizug -> buildList {
                if (typ == null) addAll(epizugVerarbeitungsAktionen(zustand, spieler))
                addAll(gemeinsameAktionen)
                addAll(anleihenAktionen(zustand, spieler))
                if (typ == null || typ in kartenAktionsTypen) addAll(kartenAktionen(zustand, spieler, typ, mitBewegungen))
                if (zustand.zonenwirtschaftAktiv) addAll(offshoreAktionen(zustand, spieler))
                addAll(konfliktAktionen(zustand, spieler))
                if (zustand.lagerwirtschaft != null) {
                    if (zug.phase == ZugPhase.Zug) addAll(lagerUeberschussAktionen(zustand, spieler,
                        LagerAuswertung.ueberschuesse(zustand, spieler)))
                    zustand.belagerungen.filter {
                        it.fuehrenderBelagerer == spieler && it.letztePluenderungsrunde != zustand.rundenzähler
                    }.forEach { belagerung ->
                        LagerAuswertung.lager(zustand, belagerung.verteidiger).filter {
                            it.standort == belagerung.standort && it.bestand.isNotEmpty()
                        }.forEach { lager ->
                            add(SpielAktion.LagerAktion.Pluendern(spieler, belagerung.standort, lager.ort, lager.bestand))
                        }
                    }
                }
                if (zug.phase == ZugPhase.Zug && typ == null &&
                    ZahlungsfaehigkeitsAuswertung.plan(zustand, spieler).automatischeAbwicklungNoetig) {
                    add(SpielAktion.ZahlungsunfaehigkeitFeststellen(spieler, zug.zugId))
                }
                add(SpielAktion.ZugBeenden)
            }
        }
    }

    /** Aktionen, die jeder noch aktive Spieler auch außerhalb seines Zuges ausführen darf. */
    private fun handelsAktionen(
        zustand: SpielZustand,
        spieler: SpielerId,
    ): List<SpielAktion> = angebotsAktionen(zustand, spieler) +
        anleihenAngebotsAktionen(zustand, spieler) +
        aussenhandelsAktionen(zustand, spieler)

    private fun angebotsAktionen(
        zustand: SpielZustand,
        spieler: SpielerId,
    ): List<SpielAktion> = buildList {
        zustand.handelsAngebote
            .filter { angebot -> angebot.status == HandelsAngebotStatus.OFFEN }
            .forEach { angebot ->
                if (angebot.anbieter == spieler) {
                    add(SpielAktion.HandelsangebotZurueckziehen(spieler, angebot.id))
                } else if (angebot.empfaenger == null || angebot.empfaenger == spieler) {
                    add(SpielAktion.HandelsangebotAnnehmen(spieler, angebot.id))
                    angebot.mindestabnahme?.takeIf { it < angebot.angeboteneRohstoffe.values.single() }?.let {
                        add(SpielAktion.HandelsangebotAnnehmen(spieler, angebot.id, it))
                    }
                    if (angebot.empfaenger != null || !zustand.mk3)
                        add(SpielAktion.HandelsangebotAblehnen(spieler, angebot.id))
                }
            }
        zustand.anleihenAngebote
            .filter { angebot -> angebot.status == HandelsAngebotStatus.OFFEN }
            .forEach { angebot ->
                if (angebot.anbieter == spieler) {
                    add(SpielAktion.AnleihenangebotZurueckziehen(spieler, angebot.id))
                } else if (angebot.empfaenger == null || angebot.empfaenger == spieler) {
                    add(SpielAktion.AnleihenangebotAnnehmen(spieler, angebot.id))
                    add(SpielAktion.AnleihenangebotAblehnen(spieler, angebot.id))
                }
            }
        val bestand = zustand.spieler.first { it.id == spieler }
        val empfaenger = zustand.spieler.map { it.id }
            .filter { it != spieler && it !in zustand.ausgeschiedeneSpieler }
        val bedarf = zustand.karte?.let { KartenAuswertung.verwaltungsStandorte(it, spieler) }.orEmpty()
            .flatMap { it.bedarf.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() * 2 }
        Rohstoff.entries.forEach { r ->
            val vorrat = bestand.rohstoffe.getOrDefault(r, 0)
            val fehlend = (bedarf.getOrDefault(r, 0) - vorrat).coerceAtLeast(0)
            val ueberschuss = (vorrat - bedarf.getOrDefault(r, 0)).coerceAtLeast(0)
            setOf(1, fehlend, ueberschuss).filter { it > 0 }.sorted().forEach { q ->
                val preis = BotPreisAuswertung.fairerGesamtpreis(zustand, spieler, r, q) ?: return@forEach
                empfaenger.forEach { ziel ->
                    fun anbieten(kauf: Boolean) {
                        val ware = mapOf(r to q)
                        val angeboten = if (kauf) emptyMap() else ware
                        val gefordert = if (kauf) ware else emptyMap()
                        val geldAn = if (kauf) preis else Geld.NULL
                        val geldGe = if (kauf) Geld.NULL else preis
                        if (zustand.handelsAngebote.none { it.status == HandelsAngebotStatus.OFFEN &&
                            it.anbieter == spieler && it.empfaenger == ziel && it.angeboteneRohstoffe == angeboten &&
                            it.geforderteRohstoffe == gefordert && it.angebotenerGeldbetrag == geldAn && it.geforderterGeldbetrag == geldGe }) {
                            add(SpielAktion.HandelsangebotErstellen(spieler, ziel, angeboten, gefordert, geldAn, geldGe))
                        }
                    }
                    if (q <= vorrat) anbieten(false)
                    // Auch Bau- und Verarbeitungsgüter können einen konkreten
                    // Kaufbedarf haben, obwohl die Verwaltung sie nicht verbraucht.
                    // Die Policy entscheidet über den Bedarf; die Engine prüft das Angebot.
                    if ((q == 1 || q <= fehlend) && preis <= bestand.geldkonto) anbieten(true)
                }
            }
        }
    }

    private fun anleihenAktionen(
        zustand: SpielZustand,
        spieler: SpielerId,
        emissionErlaubt: Boolean = true,
        aufstockungErlaubt: Boolean = true,
    ): List<SpielAktion> = buildList {
        val marktwertGrenze by lazy(LazyThreadSafetyMode.NONE) {
            MarktAuswertung.spielerMarktwert(zustand, spieler).geteiltDurch(10)
        }
        val kandidatenCent by lazy(LazyThreadSafetyMode.NONE) {
            val planFehlbetrag = ProzugAuswertung.plan(zustand)?.fehlendesGeld?.centWert
                ?: java.math.BigInteger.ZERO
            buildSet {
                add(Geld.mark(10).centWert)
                if (marktwertGrenze > Geld.NULL) add(marktwertGrenze.centWert)
                if (planFehlbetrag > java.math.BigInteger.ZERO) {
                    val hundert = 100L.toBigInteger()
                    add(((planFehlbetrag + 99L.toBigInteger()) / hundert) * hundert)
                }
                zustand.anleihen.values.filter { it.emittent == spieler }.forEach { anleihe ->
                    add(anleihe.nennwert.centWert + Geld.mark(10).centWert)
                }
            }.filter { it > java.math.BigInteger.ZERO }.sorted()
        }
        val banken by lazy(LazyThreadSafetyMode.NONE) { AnleihenAuswertung.bankangebote(zustand, spieler) }
        val platzFrei = emissionErlaubt && if (zustand.bankUndOffshoreRegelnAktiv) banken.any { it.frei > 0 }
            else AnleihenAuswertung.freieGeschaeftsbankPlaetze(zustand, spieler) > 0
        if (platzFrei) {
            kandidatenCent.forEach { nennwertCent ->
                add(
                    SpielAktion.AnleiheEmittieren(
                        spieler = spieler,
                        nennwert = Geld.cent(nennwertCent),
                        zinsBasispunkte = zustand.leitzins.wert,
                        laufzeitRunden = 3,
                    ),
                )
            }
        }
        zustand.anleihen.values.filter { it.emittent == spieler }
            .sortedBy { it.id.wert }
            .forEach { anleihe ->
                add(SpielAktion.AnleiheFreiwilligZurueckkaufen(
                    spieler,
                    anleihe.id,
                    anleihe.nennwert,
                ))
                val bank = zustand.bankUndOffshoreRegelnAktiv && anleihe.id in zustand.bankAnleihen
                if (aufstockungErlaubt || bank) {
                    val grenze = if (bank) AnleihenAuswertung.laufzeitBeiAbloesung(
                        banken, zustand.anleiheBankstandorte[anleihe.id]) else anleihe.laufzeitRunden
                    if (grenze == 0) return@forEach
                    add(SpielAktion.AnleiheAufstocken(
                        spieler = spieler,
                        alteAnleihe = anleihe.id,
                        neuerNennwert = marktwertGrenze,
                        zinsBasispunkte = maxOf(zustand.leitzins.wert, anleihe.zinsBasispunkte),
                        laufzeitRunden = minOf(grenze, anleihe.laufzeitRunden),
                    ))
                }
            }
    }

    private fun anleihenAngebotsAktionen(
        zustand: SpielZustand,
        spieler: SpielerId,
    ): List<SpielAktion> {
        val bestand = zustand.spieler.first { it.id == spieler }
        val andere = zustand.spieler.map { it.id }
            .filter { it != spieler && it !in zustand.ausgeschiedeneSpieler }
        return bestand.anleihen.sortedBy { it.wert }.flatMap { anleiheId ->
            val nennwert = zustand.anleihen[anleiheId]?.nennwert ?: return@flatMap emptyList()
            andere.map { ziel ->
                SpielAktion.AnleihenangebotErstellen(spieler, ziel, anleiheId, nennwert)
            }
        }
    }

    private fun aussenhandelsAktionen(
        zustand: SpielZustand,
        spieler: SpielerId,
    ): List<SpielAktion> = buildList {
        if (AussenhandelsAuswertung.hafenpunkte(zustand, spieler) == 0) return@buildList
        val bestand = zustand.spieler.single { it.id == spieler }
        Rohstoff.entries.forEach { rohstoff ->
            val preis = zustand.marktpreise[rohstoff]?.takeIf { it > Geld.NULL } ?: return@forEach
            if (bestand.rohstoffe.getOrDefault(rohstoff, 0) > 0) {
                val exportpreis = AussenhandelsAuswertung.gesamtpreis(
                    zustand, spieler, rohstoff, 1,
                    de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt.EXPORT,
                )
                add(
                    SpielAktion.MitAuslandHandeln(
                        spieler,
                        rohstoff,
                        1,
                        exportpreis,
                        de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt.EXPORT,
                    ),
                )
            }
            val importpreis = AussenhandelsAuswertung.gesamtpreis(
                zustand, spieler, rohstoff, 1,
                de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt.IMPORT,
            )
            if (zustand.freiePlanung() || bestand.geldkonto >= importpreis) {
                add(
                    SpielAktion.MitAuslandHandeln(
                        spieler,
                        rohstoff,
                        1,
                        importpreis,
                        de.teutonstudio.zentralbank.fachlogik.ereignis.AussenhandelsArt.IMPORT,
                    ),
                )
            }
        }
    }

    private fun konfliktRettungsAktionen(
        zustand: SpielZustand,
        spieler: SpielerId,
    ): List<SpielAktion> = zustand.konflikte
        .filter { spieler in it.teilnehmer }
        .sortedBy { it.id.wert }
        .map { SpielAktion.KriegKapitulieren(spieler, it.id) }

    private val zivileBauTypen = setOf(
        SpielAktion.EckGebaeudeBauen::class, SpielAktion.EckGebaeudeAufwerten::class,
        SpielAktion.SchieneBauen::class, SpielAktion.VerwaltungsruineReparieren::class,
        SpielAktion.AnlageErrichten::class, SpielAktion.SeewegEinrichten::class, SpielAktion.FrachtschiffBauen::class,
    )
    private val kartenAktionsTypen = zivileBauTypen + setOf(
        SpielAktion.BelegungAbreissen::class,
        SpielAktion.SeewegEntfernen::class, SpielAktion.KriegsEinheitBauen::class,
        SpielAktion.KriegsEinheitBewegen::class, SpielAktion.KriegsEinheitenBewegen::class,
        SpielAktion.VerwaltungsruineAbreissen::class,
    )

    /** Auch Brücken müssen an einem eigenen Gebäude oder einer bestehenden Strecke beginnen.
     * Die Regelprüfung klärt anschließend Besitzverhältnisse und freie Richtungen. */
    private fun Spielkarte.schienenKandidaten(spieler: SpielerId): List<KartenKante> {
        val anschluesse = buildSet {
            for (ort in belegung.ecken) if (ort.besitzer == spieler) add(ort.position)
            for (kante in belegung.kantenNachPosition.keys) {
                add(kante.anfang)
                add(kante.ende)
            }
        }
        val moeglich = moeglicheSchienenkanten()
        return buildSet {
            for (start in anschluesse) for (ziel in benachbarteEcken(start)) {
                val kante = KartenKante.zwischen(start, ziel)
                if (kante in moeglich && kante !in belegung.kantenNachPosition && kuestenfolgeErlaubt(kante)) add(kante)
            }
        }.sortedMitKanten()
    }

    private fun kartenAktionen(
        zustand: SpielZustand,
        spieler: SpielerId,
        typ: KClass<out SpielAktion>?,
        mitBewegungen: Boolean,
        nurZivilerBau: Boolean = false,
    ): List<SpielAktion> {
        val karte = zustand.karte ?: return emptyList()
        val bestand = zustand.spieler.first { it.id == spieler }
        val bezahlbar = BauteilTyp.entries.filterTo(mutableSetOf()) { zustand.freiePlanung() || rohstoffeVorhanden(bestand.rohstoffe, it.kosten) }
        val eckTypen = buildList {
            if (BauteilTyp.BAHNHOF in bezahlbar) add(EckGebaeudeTyp.BAHNHOF)
            if (BauteilTyp.HAFEN in bezahlbar) add(EckGebaeudeTyp.HAFEN)
        }
        val felder by lazy(LazyThreadSafetyMode.NONE) { karte.gelaendefelder.map { it.position }.sortedMitKartenfeldern() }
        val kanten by lazy(LazyThreadSafetyMode.NONE) { felder.flatMap { it.kanten() }.distinct().sortedMitKanten() }
        return buildList {
            if (eckTypen.isNotEmpty()) {
                karte.belegung.kanten.asSequence()
                    .filter { it.zustand == BauwerkZustand.INTAKT }
                    .flatMap { sequenceOf(it.position.anfang, it.position.ende) }
                    .distinct()
                    .filter { ecke ->
                        ecke !in karte.belegung.eckenNachPosition &&
                            angrenzendeFelder(ecke).any(karte.landNachPosition::containsKey)
                    }
                    .forEach { ecke -> eckTypen.forEach { typ -> add(SpielAktion.EckGebaeudeBauen(spieler, ecke, typ)) } }
            }
            karte.belegung.ecken.filter { it.besitzer == spieler }.forEach { belegung ->
                when (belegung.typ) {
                    EckGebaeudeTyp.BAHNHOF -> if (BauteilTyp.GROSSBAHNHOF in bezahlbar) add(
                        SpielAktion.EckGebaeudeAufwerten(
                            spieler,
                            belegung.position,
                            EckGebaeudeTyp.GROSSBAHNHOF,
                        ),
                    )
                    EckGebaeudeTyp.HAFEN -> if (BauteilTyp.GROSSHAFEN in bezahlbar) add(
                        SpielAktion.EckGebaeudeAufwerten(
                            spieler,
                            belegung.position,
                            EckGebaeudeTyp.GROSSHAFEN,
                        ),
                    )
                    else -> Unit
                }
                if (!nurZivilerBau) add(SpielAktion.BelegungAbreissen(spieler, KartenOrt.Ecke(belegung.position)))
            }
            if (BauteilTyp.EISENBAHNLINIE in bezahlbar) {
                karte.schienenKandidaten(spieler).forEach { add(SpielAktion.SchieneBauen(spieler, it)) }
            }
            if (!nurZivilerBau && karte.belegung.kanten.isNotEmpty()) {
                val kontrollen = KartenAuswertung.handelslinienKontrolle(karte)
                karte.belegung.kanten.forEach { belegung ->
                    if (spieler in kontrollen.getValue(belegung.position).verbundeneSpieler) {
                        add(SpielAktion.BelegungAbreissen(spieler, KartenOrt.Kante(belegung.position)))
                    }
                }
            }
            addAll(anlagenKandidaten(zustand, spieler))
            if (!nurZivilerBau) karte.belegung.felder.forEach { belegung ->
                add(SpielAktion.BelegungAbreissen(spieler, KartenOrt.Feld(belegung.position)))
            }
            val frei = FlottenAuswertung.freieFrachter(zustand, spieler)
            if (zustand.mk3 && BauteilTyp.FRACHTSCHIFF in bezahlbar) {
                FlottenAuswertung.angeschlosseneHaefen(zustand, spieler).forEach {
                    add(SpielAktion.FrachtschiffBauen(spieler, it))
                }
            }
            if (frei.isNotEmpty() && EckGebaeudeTyp.HAFEN in eckTypen &&
                (typ == null || typ == SpielAktion.EckGebaeudeBauen::class)) {
                felder.asSequence().flatMap { it.ecken() }.distinct()
                    .filter { it !in karte.belegung.eckenNachPosition && KartenAuswertung.istHafenstandort(karte, it) }
                    .forEach { ecke -> frei.forEach { schiff ->
                        add(SpielAktion.EckGebaeudeBauen(spieler, ecke, EckGebaeudeTyp.HAFEN,
                            Seeanschluss(schiff.heimathafen, schiff.id)))
                    } }
            }
            val haefen = if (frei.isEmpty() && BauteilTyp.FRACHTSCHIFF !in bezahlbar) emptyList() else karte.belegung.ecken
                .filter { it.besitzer == spieler && it.typ in setOf(EckGebaeudeTyp.HAFEN, EckGebaeudeTyp.GROSSHAFEN) }
                .map { it.position }
                .sorted()
            haefen.forEachIndexed { index, hafenA ->
                haefen.drop(index + 1).forEach { hafenB ->
                    FrachtRichtung.entries.filter { (it == FrachtRichtung.BEIDE) == zustand.einzelzug }.forEach { richtung ->
                        if (!zustand.mk3) add(SpielAktion.SeewegEinrichten(spieler, hafenA, hafenB, richtung))
                        else frei.filter { it.heimathafen == hafenA || it.heimathafen == hafenB }.forEach {
                            add(SpielAktion.SeewegEinrichten(spieler, hafenA, hafenB, richtung, it.id))
                        }
                    }
                }
            }
            karte.belegung.ecken.filter { it.zustand == de.teutonstudio.zentralbank.fachlogik.modell.BauwerkZustand.ZERSTOERT }
                .forEach { ruine ->
                    add(SpielAktion.VerwaltungsruineReparieren(spieler, ruine.position))
                    if (!nurZivilerBau) add(SpielAktion.VerwaltungsruineAbreissen(spieler, ruine.position))
                }
            if (nurZivilerBau) return@buildList
            karte.belegung.seewege.filter { it.besitzer == spieler }.forEach {
                add(SpielAktion.SeewegEntfernen(spieler, it.id))
            }
            val einheitenTypen = KriegsEinheitTyp.entries.filter { rohstoffeVorhanden(bestand.rohstoffe, it.bauKosten()) }
            if (einheitenTypen.isNotEmpty()) kanten.forEach { kante ->
                einheitenTypen.forEach { typ -> add(SpielAktion.KriegsEinheitBauen(spieler, typ, kante)) }
            }
            val eigeneEinheiten = if (mitBewegungen && (typ == null || typ == SpielAktion.KriegsEinheitBewegen::class ||
                typ == SpielAktion.KriegsEinheitenBewegen::class)) karte.belegung.kriegseinheiten
                .filter { it.besitzer == spieler && bestand.rohstoffe.getOrDefault(it.typ.bewegungsRohstoff, 0) > 0 }
                .sortedBy { it.id } else emptyList()
            // Pro Position nur angrenzende Kartenfelder untersuchen, auch auf offener See.
            val bewegungsZiele = mutableMapOf<KartenKante, List<KartenKante>>()
            fun ziele(start: KartenKante) = bewegungsZiele.getOrPut(start) {
                karte.benachbarteKartenkanten(start)
            }
            // Die Zielregeln hängen hier nicht von den IDs einer Teilgruppe ab.
            // Cache nur innerhalb dieses unveränderten Zustands/Spielers führen.
            val gepruefteZiele = mutableMapOf<Pair<KriegsEinheitTyp, KartenKante>, List<KartenKante>>()
            fun zulaessigeZiele(einheitenTyp: KriegsEinheitTyp, start: KartenKante) =
                gepruefteZiele.getOrPut(einheitenTyp to start) {
                    ziele(start).filter { ziel ->
                        try {
                            KartenRegelwerk.pruefeBewegungsZiel(zustand, karte, spieler, einheitenTyp, ziel)
                            true
                        } catch (abbruch: CancellationException) { throw abbruch }
                        catch (_: IllegalArgumentException) { false }
                        catch (_: IllegalStateException) { false }
                    }
                }
            if (typ != SpielAktion.KriegsEinheitenBewegen::class) eigeneEinheiten.forEach { einheit ->
                zulaessigeZiele(einheit.typ, einheit.position).forEach { naechsteKante ->
                    add(SpielAktion.KriegsEinheitBewegen(spieler, einheit.id, naechsteKante))
                }
            }
            if (typ != SpielAktion.KriegsEinheitBewegen::class) eigeneEinheiten.groupBy { it.typ to it.position }
                .entries
                .sortedWith(
                    compareBy<Map.Entry<Pair<KriegsEinheitTyp, de.teutonstudio.zentralbank.fachlogik.modell.KartenKante>, *>>(
                        { it.key.first.name },
                        { it.key.second.anfang },
                        { it.key.second.ende },
                    ),
                )
                .forEach { (typUndStart, gruppe) ->
                    if (gruppe.size < 2) return@forEach
                    val (einheitenTyp, start) = typUndStart
                    val ids = gruppe.map { it.id }
                    val treibstoff = bestand.rohstoffe.getValue(einheitenTyp.bewegungsRohstoff)
                    zulaessigeZiele(einheitenTyp, start).forEach { ziel ->
                        val grundkosten = KartenRegelwerk.bewegungsGrundkosten(karte, einheitenTyp, ziel)
                        // Je Ziel kostet eine Gruppe 1 + n * (grundkosten - 1).
                        val anzahl = if (grundkosten == 1) ids.size else minOf(ids.size, (treibstoff - 1) / (grundkosten - 1))
                        if (anzahl >= 2) {
                            add(SpielAktion.KriegsEinheitenBewegen(spieler, ids.subList(0, anzahl), ziel))
                        }
                    }
                }
        }
    }

    fun wirtschaftsAktionen(zustand: SpielZustand, spieler: SpielerId): List<SpielAktion> {
        val zug = zustand.zugStatus ?: return emptyList()
        if (zug.spieler != spieler || zustand.ergebnis != null || !zug.prozug.begonnen) return emptyList()
        val kandidaten = when (zug.phase) {
            ZugPhase.Zug, ZugPhase.Epizug -> epizugVerarbeitungsAktionen(zustand, spieler) +
                if (zustand.zonenwirtschaftAktiv) offshoreAktionen(zustand, spieler) else emptyList()
            ZugPhase.Prozug -> buildList {
                if (zustand.dualzugRegelnAktiv && zustand.zonenwirtschaftAktiv) addAll(bohrinselBauAktionen(zustand, spieler))
                zug.prozug.verwaltungsVerpflichtungen.filter { it.id !in zug.prozug.versorgteStandorte }.forEach {
                    add(SpielAktion.VerwaltungsstandortVersorgen(zug.zugId, it.id.ecke))
                }
                ProzugAuswertung.plan(zustand, mitVarianten = false)?.produktionsStandorte.orEmpty()
                    .filter { it.mitBestandMoeglicheLaeufe > 0 }.forEach {
                        add(SpielAktion.VerarbeitungAusfuehren(zug.zugId, it.standort.feld, zutat = it.zutat))
                    }
            }
        }
        return zulassigeAktionen(zustand, kandidaten)
    }

    private fun epizugVerarbeitungsAktionen(zustand: SpielZustand, spieler: SpielerId): List<SpielAktion> {
        if (!zustand.dualzugRegelnAktiv) return emptyList()
        val zug = requireNotNull(zustand.zugStatus)
        if (zustand.einzelzug) {
            val frei = zustand.frei(spieler).rohstoffe
            val netz = de.teutonstudio.zentralbank.fachlogik.planung.Verkehrsnetz(zustand, spieler)
            val gebucht = zug.prozug.produktionsBuchungen.groupingBy { it.standort.feld }
                .fold(0) { n, lauf -> n + lauf.laeufe }
            // Der Einzelzug bestimmt die Quelle beim Einfügen anhand des Felds.
            // Bots bewerten Bestände weiterhin nur in ihrem gerade ausgewählten Bereich.
            val alleBereiche = zustand.freiePlanung() && spieler == zustand.aktiverSpieler
            return ZonenAuswertung.verarbeitung(zustand, spieler).filter { ort ->
                ort.verwaltungsstandort !in zustand.entwurf?.unversorgt.orEmpty() &&
                    (alleBereiche || netz.ort(ort.verwaltungsstandort) == netz.ort(zustand.entwurf?.quelle)) &&
                    (gebucht[ort.feld] ?: 0) < ort.maximaleLaeufe &&
                    (zustand.freiePlanung() || rohstoffeVorhanden(frei, ort.einsatzJeLauf))
            }.map { SpielAktion.VerarbeitungAusfuehren(zug.zugId, it.feld, zutat = it.zutat) }
        }
        val gebucht = zug.prozug.produktionsBuchungen.mapTo(hashSetOf()) { it.standort.feld }
        val versorgt = zug.prozug.versorgteStandorte.mapTo(hashSetOf()) { it.ecke }
        return ZonenAuswertung.verarbeitung(zustand, spieler)
            .filter { it.feld !in gebucht && it.verwaltungsstandort in versorgt }
            .map { SpielAktion.VerarbeitungAusfuehren(zug.zugId, it.feld, zutat = it.zutat) }
    }

    private fun bohrinselBauAktionen(zustand: SpielZustand, spieler: SpielerId): List<SpielAktion.Offshore.BohrinselBauen> {
        val karte = zustand.karte ?: return emptyList()
        val belegt = zustand.bohrinseln.mapTo(hashSetOf()) { it.feld }
        return karte.vorkommen.filter { it.art == VorkommensArt.WASSEROEL && it.position !in belegt }
            .map { SpielAktion.Offshore.BohrinselBauen(spieler, it.position) }
    }

    private fun offshoreAktionen(zustand: SpielZustand, spieler: SpielerId): List<SpielAktion> = buildList {
        val karte = zustand.karte ?: return@buildList
        addAll(bohrinselBauAktionen(zustand, spieler))
        val eigeneHaefen = karte.belegung.ecken.filter {
            it.besitzer == spieler && it.typ in setOf(EckGebaeudeTyp.HAFEN, EckGebaeudeTyp.GROSSHAFEN)
        }
        val eigeneSchiffe = karte.belegung.seewege.filter { it.besitzer == spieler }
        val kriegsschiffe = karte.belegung.kriegseinheiten.filter {
            it.besitzer == spieler && it.typ == KriegsEinheitTyp.KRIEGSSCHIFF
        }
        val gruppen = if (zustand.bankUndOffshoreRegelnAktiv) zustand.bohrinseln.bohrinselgruppen() else emptyMap()
        val nachInsel = zustand.oelauftraege.associateBy(Oelauftrag::insel)
        zustand.bohrinseln.forEach { insel ->
            if (insel.besitzer == spieler) {
                val auftraege = (gruppen[insel.feld] ?: listOf(insel.feld)).mapNotNull(nachInsel::get)
                val aktuell = auftraege.singleOrNull()
                if (aktuell != null || insel.feld in nachInsel) {
                    add(SpielAktion.Offshore.OelauftragEntfernen(spieler, insel.feld))
                }
                if (auftraege.size > 1) return@forEach
                eigeneHaefen.forEach { hafen ->
                    if (zustand.mk3) {
                        FlottenAuswertung.freieFrachter(zustand, spieler).filter { it.heimathafen == hafen.position }
                            .forEach { add(SpielAktion.Offshore.OelauftragSetzen(spieler, insel.feld, hafen.position, it.id)) }
                        return@forEach
                    }
                    if (aktuell?.hafen != hafen.position || !aktuell.eigenerFrachter) {
                        add(SpielAktion.Offshore.OelauftragSetzen(spieler, insel.feld, hafen.position))
                    }
                    eigeneSchiffe.filter { hafen.position in listOf(it.hafenA, it.hafenB) }.forEach { schiff ->
                        if (aktuell?.schiff != schiff.id || aktuell.hafen != hafen.position) {
                            add(SpielAktion.Offshore.OelauftragSetzen(spieler, insel.feld, hafen.position, schiff.id))
                        }
                    }
                }
            } else if (insel.rohoel > 0) {
                val kanten = insel.feld.kanten()
                kriegsschiffe.filter { it.position in kanten }.forEach {
                    add(SpielAktion.Offshore.BohrinselUeberfallen(spieler, insel.feld, it.id))
                }
            }
        }
    }

    private fun lagerbauKandidaten(zustand: SpielZustand, spieler: SpielerId): List<SpielAktion.AnlageErrichten> {
        if (zustand.lagerwirtschaft == null) return emptyList()
        val karte = zustand.karte ?: return emptyList()
        val bestand = zustand.spieler.first { it.id == spieler }.rohstoffe
        if (!zustand.freiePlanung() && !rohstoffeVorhanden(bestand, BauteilTyp.LAGER.kosten)) return emptyList()
        val anlage = FeldAnlage.Wirtschaftsregion(BauteilTyp.LAGER)
        val erreichbar = KartenAuswertung.verwaltungswege(requireNotNull(zustand.karteMitHandelswegen()), spieler, zustand.konflikte)
        return erreichbar.keys.flatMap { ecke ->
            KartenAuswertung.einzugsEntfernungen(karte, ecke, karte.radiusFuer(karte.belegung.eckenNachPosition.getValue(ecke).typ)).keys
        }.distinct().filter { it !in karte.belegung.felderNachPosition && !karte.istTeichfeld(it) }
            .map { SpielAktion.AnlageErrichten(spieler, it, anlage) }
    }

    private fun anlagenKandidaten(zustand: SpielZustand, spieler: SpielerId): List<SpielAktion> {
        val karte = zustand.karte ?: return emptyList()
        val bestand = zustand.spieler.first { it.id == spieler }.rohstoffe
        val anlagen = BauteilTyp.entries.asSequence()
            .filter { it != BauteilTyp.LAGER && it.art == BauteilArt.WIRTSCHAFTSREGION && (zustand.freiePlanung() || rohstoffeVorhanden(bestand, it.kosten)) }
            .map { FeldAnlage.Wirtschaftsregion(it) }.toList()
        return buildList {
            addAll(lagerbauKandidaten(zustand, spieler))
            if (anlagen.isNotEmpty()) karte.gelaendefelder.forEach { feld ->
                if (feld.position !in karte.belegung.felderNachPosition) {
                    anlagen.forEach { add(SpielAktion.AnlageErrichten(spieler, feld.position, it)) }
                }
            }
        }
    }

    private fun konfliktAktionen(
        zustand: SpielZustand,
        spieler: SpielerId,
    ): List<SpielAktion> = buildList {
        zustand.spieler.map { it.id }
            .filter { it != spieler && it !in zustand.ausgeschiedeneSpieler }
            .forEach { gegner -> add(SpielAktion.KriegErklaeren(spieler, gegner)) }
        zustand.friedensvertraege
            .filter {
                it.abgeschlossenInRunde == null && spieler in it.beteiligteSpieler &&
                    spieler !in it.angenommenVon
            }
            .sortedBy { it.id.wert }
            .forEach { add(SpielAktion.FriedensvertragAnnehmen(spieler, it.id)) }
        zustand.konflikte.sortedBy { it.id.wert }.forEach { konflikt ->
            if (spieler !in konflikt.teilnehmer) {
                KriegsSeite.entries.forEach { seite ->
                    add(SpielAktion.KriegsAllianzBeitreten(spieler, konflikt.id, seite))
                }
                return@forEach
            }
            val gegner = konflikt.teilnehmer
                .filter { konflikt.betrifft(spieler, it) }
                .sortedBy { it.wert }
            gegner.forEach { ziel ->
                add(SpielAktion.WaffenstillstandAnbieten(spieler, konflikt.id, ziel))
                add(SpielAktion.UnabhaengigenFriedenSchliessen(spieler, konflikt.id, ziel))
            }
            add(SpielAktion.KriegKapitulieren(spieler, konflikt.id))
            val offenerVertrag = zustand.friedensvertraege.any {
                it.krieg == konflikt.id && it.abgeschlossenInRunde == null
            }
            if (!offenerVertrag) {
                val alle = konflikt.teilnehmer.sortedBy { it.wert }.toCollection(linkedSetOf())
                val eigeneSeite = when (konflikt.seiteVon(spieler)) {
                    KriegsSeite.AGGRESSOREN -> konflikt.aggressoren
                    KriegsSeite.VERTEIDIGER -> konflikt.verteidiger
                    null -> emptySet()
                }.sortedBy { it.wert }.toCollection(linkedSetOf())
                val andereSeite = (alle - eigeneSeite).sortedBy { it.wert }
                    .toCollection(linkedSetOf())
                val id = FriedensvertragId("frieden-${zustand.naechsteFriedensvertragNummer}")
                add(SpielAktion.FriedensvertragVorschlagen(
                    spieler,
                    Friedensvertrag(
                        id = id,
                        krieg = konflikt.id,
                        beteiligteSpieler = alle,
                        unentschiedeneTeilnehmer = alle,
                        ausscheidendeTeilnehmer = alle,
                        angenommenVon = setOf(spieler),
                    ),
                ))
                add(SpielAktion.FriedensvertragVorschlagen(
                    spieler,
                    Friedensvertrag(
                        id = id,
                        krieg = konflikt.id,
                        beteiligteSpieler = alle,
                        gewinner = eigeneSeite,
                        verlierer = andereSeite,
                        ausscheidendeTeilnehmer = alle,
                        angenommenVon = setOf(spieler),
                    ),
                ))
                add(SpielAktion.FriedensvertragVorschlagen(
                    spieler,
                    Friedensvertrag(
                        id = id,
                        krieg = konflikt.id,
                        beteiligteSpieler = alle,
                        gewinner = andereSeite,
                        verlierer = eigeneSeite,
                        ausscheidendeTeilnehmer = alle,
                        angenommenVon = setOf(spieler),
                    ),
                ))
            }
        }
    }

    private fun ressourcenTransferAktionen(
        zustand: SpielZustand,
        spieler: SpielerId,
    ): List<SpielAktion> {
        val bestand = zustand.spieler.single { it.id == spieler }
        val verbuendete = zustand.konflikte.flatMap { konflikt ->
            when (konflikt.seiteVon(spieler)) {
                KriegsSeite.AGGRESSOREN -> konflikt.aggressoren - spieler
                KriegsSeite.VERTEIDIGER -> konflikt.verteidiger - spieler
                null -> emptySet()
            }
        }.filterNot { it in zustand.ausgeschiedeneSpieler }
            .distinct()
            .sortedBy { it.wert }
        return buildList {
            verbuendete.forEach { empfaenger ->
                bestand.rohstoffe.entries.sortedBy { it.key.name }
                    .filter { it.value > 0 }
                    .forEach { (rohstoff, _) ->
                        add(SpielAktion.RessourcenUebertragen(
                            spieler,
                            empfaenger,
                            rohstoffe = mapOf(rohstoff to 1),
                        ))
                    }
                if (bestand.geldkonto >= Geld.mark(1)) {
                    add(SpielAktion.RessourcenUebertragen(
                        spieler,
                        empfaenger,
                        geld = Geld.mark(1),
                    ))
                }
            }
        }
    }

    private fun rundeNullAktionen(
        zustand: SpielZustand,
        spieler: SpielerId,
    ): List<SpielAktion> {
        val karte = zustand.karte ?: return emptyList()
        val felder = karte.gelaendefelder.map { it.position }.sortedMitKartenfeldern()
        val ecken = felder.flatMap { it.ecken() }.distinct().sorted()
        val rest = zustand.rundeNullRestbestand?.get(spieler).orEmpty()
        val freieWirtschaft = zustand.rundeNullFreieWirtschaftseinheiten.getOrDefault(spieler, 0)
        return buildList {
            if (rest.getOrDefault(BauteilTyp.HAUPTBAHNHOF, 0) > 0 || rest.isEmpty()) {
                ecken.forEach { add(SpielAktion.HauptbahnhofPlatzieren(spieler, it)) }
            }
            mapOf(
                BauteilTyp.BAHNHOF to EckGebaeudeTyp.BAHNHOF,
                BauteilTyp.HAFEN to EckGebaeudeTyp.HAFEN,
            ).forEach { (bauteil, typ) ->
                if (rest.getOrDefault(bauteil, 0) > 0) {
                    ecken.forEach { add(SpielAktion.EckGebaeudeBauen(spieler, it, typ)) }
                }
            }
            if (rest.getOrDefault(BauteilTyp.EISENBAHNLINIE, 0) > 0) {
                karte.schienenKandidaten(spieler).forEach { add(SpielAktion.SchieneBauen(spieler, it)) }
            }
            rest.entries.filter { (typ, menge) ->
                menge > 0 && typ.art == BauteilArt.WIRTSCHAFTSREGION
            }.forEach { (typ, _) ->
                felder.forEach { feld ->
                    add(SpielAktion.AnlageErrichten(spieler, feld, FeldAnlage.Wirtschaftsregion(typ)))
                }
            }
            if (freieWirtschaft > 0) {
                BauteilTyp.entries.filter { it.art == BauteilArt.WIRTSCHAFTSREGION }.forEach { typ ->
                    felder.forEach { feld ->
                        add(SpielAktion.AnlageErrichten(spieler, feld, FeldAnlage.Wirtschaftsregion(typ)))
                    }
                }
            }
        }
    }

    private fun List<de.teutonstudio.zentralbank.fachlogik.modell.KartenFeld>.sortedMitKartenfeldern() =
        sortedWith(compareBy({ it.zeile }, { it.spalte }, { it.haelfte.name }))

    private fun Iterable<KartenKante>.sortedMitKanten() =
        sortedWith(compareBy({ it.anfang.y }, { it.anfang.x }, { it.ende.y }, { it.ende.x }))

}
