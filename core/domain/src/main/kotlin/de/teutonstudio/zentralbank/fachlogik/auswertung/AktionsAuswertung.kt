package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilArt
import de.teutonstudio.zentralbank.fachlogik.modell.BauteilTyp
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.FeldAnlage
import de.teutonstudio.zentralbank.fachlogik.modell.FrachtRichtung
import de.teutonstudio.zentralbank.fachlogik.modell.Friedensvertrag
import de.teutonstudio.zentralbank.fachlogik.modell.FriedensvertragId
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.HandelsAngebotStatus
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsEinheitTyp
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsSeite
import de.teutonstudio.zentralbank.fachlogik.modell.Rohstoff
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.fachlogik.modell.ecken
import de.teutonstudio.zentralbank.fachlogik.modell.bauKosten
import de.teutonstudio.zentralbank.fachlogik.modell.kanten
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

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

    fun erlaubteAktionen(
        zustand: SpielZustand,
        spieler: SpielerId,
        vorauswahl: (SpielAktion) -> Boolean = { true },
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
                        it is SpielAktion.FriedensvertragAnnehmen || it is SpielAktion.WaffenstillstandAnnehmen ||
                            it is SpielAktion.WaffenstillstandAnbieten || it is SpielAktion.FriedensvertragVorschlagen
                    }).filter(vorauswahl)),
            )
        }

        val kandidaten = if (zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL) {
            rundeNullAktionen(zustand, spieler)
        } else {
            regulaereAktionen(zustand, spieler)
        }
        return AktionsRaum(spieler = spieler, aktionen = zulassigeAktionen(zustand, kandidaten.filter(vorauswahl)))
    }

    private fun zulassigeAktionen(
        zustand: SpielZustand,
        kandidaten: List<SpielAktion>,
    ): List<SpielAktion> {
        val pruefe = StandardSpielEngine().aktionsPruefer(zustand)
        return kandidaten
            .filter { kannKartenbauBezahlen(zustand, it) }
            .distinct()
            .let(::sortierteKandidaten)
            .filter { aktion -> pruefe(aktion).isSuccess }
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
        if (zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL) return true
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
            is SpielAktion.SeewegEinrichten -> aktion.spieler to BauteilTyp.FRACHTSCHIFF.kosten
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

    private fun rohstoffeVorhanden(bestand: Map<Rohstoff, Int>, bedarf: Map<Rohstoff, Int>): Boolean =
        bedarf.all { (rohstoff, menge) -> bestand.getOrDefault(rohstoff, 0) >= menge }

    fun aktionsSchluessel(aktion: SpielAktion): String =
        sortierJson.encodeToString(aktionsSerializer, aktion)

    private fun regulaereAktionen(
        zustand: SpielZustand,
        spieler: SpielerId,
    ): List<SpielAktion> {
        val zug = zustand.zugStatus ?: return emptyList()
        if (zug.spieler != spieler) return emptyList()
        if (!zug.prozug.begonnen) {
            return listOf(SpielAktion.ProzugBeginnen(zug.zugId)) + handelsAktionen(zustand, spieler)
        }
        val gemeinsameAktionen = handelsAktionen(zustand, spieler) +
            ressourcenTransferAktionen(zustand, spieler)
        return when (zug.phase) {
            ZugPhase.Prozug -> {
                val plan = ProzugAuswertung.plan(zustand, mitVarianten = false)
                val zahlungsplan = ZahlungsfaehigkeitsAuswertung.plan(zustand, spieler)
                buildList {
                    plan?.produktionsStandorte
                        ?.filter { it.verbleibendeLaeufe > 0 && it.mitBestandMoeglicheLaeufe > 0 }
                        ?.forEach { standort ->
                            add(SpielAktion.VerarbeitungAusfuehren(zug.zugId, standort.standort.feld))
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
            ZugPhase.Epizug -> buildList {
                addAll(gemeinsameAktionen)
                addAll(anleihenAktionen(zustand, spieler))
                addAll(kartenAktionen(zustand, spieler))
                addAll(konfliktAktionen(zustand, spieler))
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
                    if (q <= fehlend && preis <= bestand.geldkonto) anbieten(true)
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
        if (emissionErlaubt && AnleihenAuswertung.freieGeschaeftsbankPlaetze(zustand, spieler) > 0) {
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
                if (aufstockungErlaubt) {
                    add(SpielAktion.AnleiheAufstocken(
                        spieler = spieler,
                        alteAnleihe = anleihe.id,
                        neuerNennwert = marktwertGrenze,
                        zinsBasispunkte = maxOf(zustand.leitzins.wert, anleihe.zinsBasispunkte),
                        laufzeitRunden = maxOf(1, anleihe.laufzeitRunden),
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
        val karte = zustand.karte ?: return@buildList
        if (!de.teutonstudio.zentralbank.fachlogik.auswertung.KartenAuswertung
                .kannAussenhandelBetreiben(karte, spieler, zustand.konflikte)
        ) return@buildList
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
            if (bestand.geldkonto >= importpreis) {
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

    private fun kartenAktionen(
        zustand: SpielZustand,
        spieler: SpielerId,
    ): List<SpielAktion> {
        val karte = zustand.karte ?: return emptyList()
        val bestand = zustand.spieler.first { it.id == spieler }
        val bezahlbar = BauteilTyp.entries.filterTo(mutableSetOf()) { rohstoffeVorhanden(bestand.rohstoffe, it.kosten) }
        val einheitenTypen = KriegsEinheitTyp.entries.filter { rohstoffeVorhanden(bestand.rohstoffe, it.bauKosten()) }
        val eckTypen = buildList {
            if (BauteilTyp.BAHNHOF in bezahlbar) add(EckGebaeudeTyp.BAHNHOF)
            if (BauteilTyp.HAFEN in bezahlbar) add(EckGebaeudeTyp.HAFEN)
        }
        val felder by lazy(LazyThreadSafetyMode.NONE) { karte.gelaendefelder.map { it.position }.sortedMitKartenfeldern() }
        val ecken by lazy(LazyThreadSafetyMode.NONE) { felder.flatMap { it.ecken() }.distinct().sorted() }
        val kanten by lazy(LazyThreadSafetyMode.NONE) { felder.flatMap { it.kanten() }.distinct().sortedMitKanten() }
        return buildList {
            if (eckTypen.isNotEmpty()) ecken.forEach { ecke ->
                eckTypen.forEach { typ -> add(SpielAktion.EckGebaeudeBauen(spieler, ecke, typ)) }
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
                add(SpielAktion.BelegungAbreissen(spieler, KartenOrt.Ecke(belegung.position)))
            }
            if (BauteilTyp.EISENBAHNLINIE in bezahlbar) kanten.forEach { kante -> add(SpielAktion.SchieneBauen(spieler, kante)) }
            if (karte.belegung.kanten.isNotEmpty()) {
                val kontrollen = KartenAuswertung.handelslinienKontrolle(karte)
                karte.belegung.kanten.forEach { belegung ->
                    if (spieler in kontrollen.getValue(belegung.position).verbundeneSpieler) {
                        add(SpielAktion.BelegungAbreissen(spieler, KartenOrt.Kante(belegung.position)))
                    }
                }
            }
            val wirtschaftstypen = BauteilTyp.entries
                .filter { it.art == BauteilArt.WIRTSCHAFTSREGION && it in bezahlbar }
            if (wirtschaftstypen.isNotEmpty()) felder.forEach { feld ->
                wirtschaftstypen.forEach { typ ->
                    add(SpielAktion.AnlageErrichten(spieler, feld, FeldAnlage.Wirtschaftsregion(typ)))
                }
            }
            karte.belegung.felder.forEach { belegung ->
                add(SpielAktion.BelegungAbreissen(spieler, KartenOrt.Feld(belegung.position)))
            }
            val haefen = if (BauteilTyp.FRACHTSCHIFF !in bezahlbar) emptyList() else karte.belegung.ecken
                .filter { it.besitzer == spieler && it.typ in setOf(EckGebaeudeTyp.HAFEN, EckGebaeudeTyp.GROSSHAFEN) }
                .map { it.position }
                .sorted()
            haefen.forEachIndexed { index, hafenA ->
                haefen.drop(index + 1).forEach { hafenB ->
                    FrachtRichtung.entries.forEach { richtung ->
                        add(SpielAktion.SeewegEinrichten(spieler, hafenA, hafenB, richtung))
                    }
                }
            }
            karte.belegung.seewege.filter { it.besitzer == spieler }.forEach {
                add(SpielAktion.SeewegEntfernen(spieler, it.id))
            }
            if (einheitenTypen.isNotEmpty()) kanten.forEach { kante ->
                einheitenTypen.forEach { typ -> add(SpielAktion.KriegsEinheitBauen(spieler, typ, kante)) }
            }
            val eigeneEinheiten = karte.belegung.kriegseinheiten
                .filter { it.besitzer == spieler }
                .sortedBy { it.id }
            eigeneEinheiten.forEach { einheit ->
                kanten.filter { de.teutonstudio.zentralbank.fachlogik.modell.sindBenachbarteKanten(
                    einheit.position,
                    it,
                ) }.forEach { naechsteKante ->
                    add(SpielAktion.KriegsEinheitBewegen(spieler, einheit.id, naechsteKante))
                }
            }
            eigeneEinheiten.groupBy { it.typ to it.position }
                .entries
                .sortedWith(
                    compareBy<Map.Entry<Pair<KriegsEinheitTyp, de.teutonstudio.zentralbank.fachlogik.modell.KartenKante>, *>>(
                        { it.key.first.name },
                        { it.key.second.anfang },
                        { it.key.second.ende },
                    ),
                )
                .forEach { (_, gruppe) ->
                    val ids = gruppe.map { it.id }.sorted()
                    if (ids.size < 2) return@forEach
                    val ziele = kanten.filter {
                        de.teutonstudio.zentralbank.fachlogik.modell.sindBenachbarteKanten(
                            gruppe.first().position,
                            it,
                        )
                    }
                    ids.teilmengenAbZwei().forEach { teilnehmer ->
                        ziele.forEach { ziel ->
                            add(SpielAktion.KriegsEinheitenBewegen(spieler, teilnehmer, ziel))
                        }
                    }
                }
            karte.belegung.ecken.filter { it.zustand == de.teutonstudio.zentralbank.fachlogik.modell.BauwerkZustand.ZERSTOERT }
                .forEach { ruine ->
                    add(SpielAktion.VerwaltungsruineReparieren(spieler, ruine.position))
                    add(SpielAktion.VerwaltungsruineAbreissen(spieler, ruine.position))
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
                if (konflikt.waffenstillstandsAngebote.any { it.von == ziel && it.an == spieler }) {
                    add(SpielAktion.WaffenstillstandAnnehmen(spieler, konflikt.id, ziel))
                }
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
        val kanten = felder.flatMap { it.kanten() }.distinct().sortedMitKanten()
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
                kanten.forEach { add(SpielAktion.SchieneBauen(spieler, it)) }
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

    private fun List<de.teutonstudio.zentralbank.fachlogik.modell.KartenKante>.sortedMitKanten() =
        sortedWith(compareBy({ it.anfang.y }, { it.anfang.x }, { it.ende.y }, { it.ende.x }))

    private fun List<String>.teilmengenAbZwei(): List<List<String>> = buildList {
        fun sammeln(index: Int, aktuell: MutableList<String>) {
            if (index == this@teilmengenAbZwei.size) {
                if (aktuell.size >= 2) add(aktuell.toList())
                return
            }
            sammeln(index + 1, aktuell)
            aktuell += this@teilmengenAbZwei[index]
            sammeln(index + 1, aktuell)
            aktuell.removeAt(aktuell.lastIndex)
        }
        sammeln(0, mutableListOf())
    }.sortedWith(compareBy<List<String>>({ it.size }, { it.joinToString("\u0000") }))
}
