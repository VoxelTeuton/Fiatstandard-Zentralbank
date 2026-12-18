package de.teutonstudio.zentralbank.fachlogik.engine

import de.teutonstudio.zentralbank.fachlogik.auswertung.TruppenWege
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.auswertung.ProzugAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.RundenAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.SpielEndeAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.AktionsAuswertung
import de.teutonstudio.zentralbank.fachlogik.auswertung.ZustandsInvarianten
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.SpielZustand
import de.teutonstudio.zentralbank.fachlogik.modell.Spielabschnitt
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerId
import de.teutonstudio.zentralbank.fachlogik.modell.ZugPhase
import de.teutonstudio.zentralbank.fachlogik.modell.Anleihe
import de.teutonstudio.zentralbank.fachlogik.modell.AnleiheId
import de.teutonstudio.zentralbank.fachlogik.ereignis.KartenAenderungsGrund
import de.teutonstudio.zentralbank.fachlogik.modell.HandelsAngebot
import de.teutonstudio.zentralbank.fachlogik.modell.HandelsAngebotId
import de.teutonstudio.zentralbank.fachlogik.modell.AnleihenAngebot
import de.teutonstudio.zentralbank.fachlogik.modell.AnleihenAngebotId
import de.teutonstudio.zentralbank.fachlogik.modell.HandelsAngebotStatus
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk
import de.teutonstudio.zentralbank.fachlogik.regelwerk.KartenRegelwerk
import de.teutonstudio.zentralbank.fachlogik.regelwerk.ZugRegelwerk
import de.teutonstudio.zentralbank.fachlogik.auswertung.AnleihenAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.KontoId
import de.teutonstudio.zentralbank.fachlogik.modell.Geld
import de.teutonstudio.zentralbank.fachlogik.modell.FriedensvertragId
import de.teutonstudio.zentralbank.fachlogik.modell.SpielerPaar
import de.teutonstudio.zentralbank.fachlogik.auswertung.ErreichbarkeitsAuswertung
import de.teutonstudio.zentralbank.fachlogik.modell.BauwerkZustand
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp
import de.teutonstudio.zentralbank.fachlogik.modell.KartenEcke
import de.teutonstudio.zentralbank.fachlogik.modell.KartenKante
import de.teutonstudio.zentralbank.fachlogik.modell.KriegsEinheitTyp
import de.teutonstudio.zentralbank.fachlogik.auswertung.WaffenstillstandsAuswertung
import kotlin.reflect.KClass

class StandardSpielEngine(private val automatischenProzugBeginnen: Boolean = true) : SpielEngine, TypisierteAktionsAuswahl {
    override fun pruefe(zustand: SpielZustand, aktion: SpielAktion): Result<Unit> =
        aktionsPruefer(zustand)(aktion)

    override fun anwenden(
        zustand: SpielZustand,
        aktion: SpielAktion,
    ): Result<SpielSchrittErgebnis> = runCatching {
        ZustandsInvarianten.pruefe(zustand).getOrThrow()
        anwendenMitGeprueftemAusgangszustand(zustand, aktion)
    }

    /** Prüft viele Kandidaten am selben unveränderlichen Snapshot. */
    internal fun aktionsPruefer(zustand: SpielZustand): (SpielAktion) -> Result<Unit> {
        val ausgang = ZustandsInvarianten.pruefe(zustand)
        return { aktion -> ausgang.mapCatching {
            when {
                aktion is SpielAktion.AnlageErrichten && (!zustand.mk3 || zustand.handelsAngebote.isEmpty()) -> {
                    val ereignis = anlagenEreignis(aktion)
                    ZugRegelwerk.pruefeFreigabe(zustand, ereignis)
                    KartenRegelwerk.pruefeAnlagenbau(zustand, ereignis)
                }
                !pruefeEinfacheBewegung(zustand, aktion) -> anwendenMitGeprueftemAusgangszustand(zustand, aktion)
            }
            Unit
        } }
    }

    /** Eine feste Auswahl je Anfrage; die kopierten IDs sind von Aufruferänderungen getrennt. */
    internal fun bewegungsPruefer(zustand: SpielZustand, spieler: SpielerId, ids: List<String>): (KartenKante) -> Result<Unit> {
        val fest = ids.sorted()
        val ausgang = ZustandsInvarianten.pruefe(zustand)
        val auswahl by lazy { runCatching { KartenRegelwerk.bereiteTruppenAuswahlVor(zustand, spieler, fest) } }
        return { ziel -> ausgang.mapCatching {
            if (istEinfacheBewegung(zustand, spieler, ziel)) {
                val fahrt = TruppenWege.bewegung(zustand, spieler, fest, ziel)
                ZugRegelwerk.pruefeFreigabe(zustand, if (fest.size == 1) fahrt.einzeln() else fahrt)
                KartenRegelwerk.bereiteTruppenBewegungVor(auswahl.getOrThrow(), fahrt.weg, fahrt.unterBruecken)
            } else {
                val aktion = if (fest.size == 1) SpielAktion.KriegsEinheitBewegen(spieler, fest.single(), ziel)
                    else SpielAktion.KriegsEinheitenBewegen(spieler, fest, ziel)
                anwendenMitGeprueftemAusgangszustand(zustand, aktion)
            }
            Unit
        } }
    }

    private fun istEinfacheBewegung(zustand: SpielZustand, spieler: SpielerId, ziel: KartenKante): Boolean {
        val belegung = zustand.karte?.belegung ?: return false
        return ziel.anfang !in belegung.eckenNachPosition && ziel.ende !in belegung.eckenNachPosition &&
            belegung.kriegseinheitenNachPosition[ziel].orEmpty().none { it.besitzer != spieler }
    }

    /** Ohne Gegner oder Eckgebäude ändern sich nur geprüfter Vorrat und legale Positionen. */
    private fun pruefeEinfacheBewegung(zustand: SpielZustand, aktion: SpielAktion): Boolean {
        val (spieler, ziel) = when (aktion) {
            is SpielAktion.KriegsEinheitBewegen -> aktion.spieler to aktion.naechsteKante
            is SpielAktion.KriegsEinheitenBewegen -> aktion.spieler to aktion.naechsteKante
            else -> return false
        }
        if (!istEinfacheBewegung(zustand, spieler, ziel)) return false
        val ereignis = bewegungsEreignis(zustand, aktion)
        ZugRegelwerk.pruefeFreigabe(zustand, ereignis)
        when (ereignis) {
            is SpielEreignis.KriegsEinheitBewegt -> KartenRegelwerk.bereiteTruppenBewegungVor(zustand, ereignis.spieler, listOf(ereignis.id), ereignis.weg, ereignis.unterBruecken)
            is SpielEreignis.KriegsEinheitenBewegt -> KartenRegelwerk.bereiteTruppenBewegungVor(zustand, ereignis.spieler, ereignis.ids, ereignis.weg, ereignis.unterBruecken)
            else -> error("Keine Bewegungsaktion.")
        }
        return true
    }

    private fun anwendenMitGeprueftemAusgangszustand(
        zustand: SpielZustand,
        aktion: SpielAktion,
    ): SpielSchrittErgebnis {
        if (aktion is SpielAktion.StartaufstellungBestaetigen) {
            return startaufstellungAnwenden(zustand, aktion)
        }
        val ergebnis = if (aktion is SpielAktion.KriegsEinheitBewegen || aktion is SpielAktion.KriegsEinheitenBewegen) {
            // Kampf und Belagerung benötigen bereits den fortgeschriebenen
            // Zustand. Diesen weiterverwenden, statt alle Ereignisse erneut anzuwenden.
            bewegungsSchritt(zustand, aktion)
        } else {
            val ereignisse = ereignisseFuer(zustand, aktion)
            // Bei Insolvenz wird der bestätigte Pflichtstand abgewickelt, ohne offene Plankosten zu buchen.
            val basis = if (aktion is SpielAktion.ZahlungsunfaehigkeitFeststellen ||
                aktion is SpielAktion.SchuldenstrichDurchfuehren) zustand.entwurf?.pflichtBasis ?: zustand else zustand
            val folgezustand = ereignisse.fold(basis) { zwischenzustand, ereignis ->
                SpielRegelwerk.wendeAn(zwischenzustand, ereignis).getOrThrow()
            }
            SpielSchrittErgebnis(folgezustand, ereignisse)
        }
        val mitZugfolgen = if (zustand.dualzugRegelnAktiv && zustand.spielabschnitt == Spielabschnitt.REGULAER &&
            ergebnis.zustand.ergebnis == null &&
            ergebnis.zustand.zugStatus?.zugId != zustand.zugStatus?.zugId
        ) vervollstaendigeZugwechsel(zustand, ergebnis) else ergebnis
        val aktualisiert = if (mitZugfolgen.zustand.rundenzähler == zustand.rundenzähler &&
            mitZugfolgen.zustand.ergebnis == null
        ) aktualisiereBelagerungen(zustand, mitZugfolgen) else mitZugfolgen
        val aufgehoben = if (aktualisiert.zustand.konflikte != zustand.konflikte) {
            WaffenstillstandsAuswertung.ungueltigeAngebote(aktualisiert.zustand)
        } else emptyList()
        val endzustand = aufgehoben.fold(aktualisiert.zustand) { stand, ereignis ->
            SpielRegelwerk.wendeAn(stand, ereignis).getOrThrow()
        }
        ZustandsInvarianten.pruefe(endzustand).getOrThrow()
        return if (aufgehoben.isEmpty()) aktualisiert
        else SpielSchrittErgebnis(endzustand, aktualisiert.ereignisse + aufgehoben)
    }

    private fun startaufstellungAnwenden(
        basis: SpielZustand,
        aktion: SpielAktion.StartaufstellungBestaetigen,
    ): SpielSchrittErgebnis {
        require(aktion.platzierungen.isNotEmpty()) { "Die Startaufstellung ist leer." }
        var zustand = basis
        val ereignisse = buildList {
            for (platzierung in aktion.platzierungen) {
                val spieler = when (platzierung) {
                    is SpielAktion.HauptbahnhofPlatzieren -> platzierung.spieler
                    is SpielAktion.EckGebaeudeBauen -> platzierung.spieler
                    is SpielAktion.SchieneBauen -> platzierung.spieler
                    is SpielAktion.AnlageErrichten -> platzierung.spieler
                    else -> error("Die Aufstellung darf nur Startbauten enthalten.")
                }
                require(zustand.spielabschnitt == Spielabschnitt.RUNDE_NULL &&
                    zustand.aktiverSpieler == aktion.spieler && spieler == aktion.spieler
                ) { "Nur der aktive Spieler darf seine eigene Startaufstellung bestätigen." }
                val schritt = anwendenMitGeprueftemAusgangszustand(zustand, platzierung)
                zustand = schritt.zustand
                addAll(schritt.ereignisse)
            }
        }
        require(zustand.spielabschnitt != Spielabschnitt.RUNDE_NULL || zustand.aktiverSpieler != aktion.spieler) {
            "Platziere zuerst alle verfügbaren Startbauwerke."
        }
        return SpielSchrittErgebnis(zustand, ereignisse)
    }

    override fun erlaubteAktionen(
        zustand: SpielZustand,
        spieler: SpielerId,
    ): List<SpielAktion> {
        return AktionsAuswertung.erlaubteAktionen(zustand, spieler).aktionen
    }

    override fun erlaubteAktionenVomTyp(
        zustand: SpielZustand,
        spieler: SpielerId,
        typ: KClass<out SpielAktion>,
    ): List<SpielAktion> = AktionsAuswertung.erlaubteAktionenVomTyp(zustand, spieler, typ).aktionen

    override fun erlaubteAktionenOhneTruppenbewegungen(zustand: SpielZustand, spieler: SpielerId): List<SpielAktion> =
        AktionsAuswertung.erlaubteAktionenOhneTruppenbewegungen(zustand, spieler).aktionen

    private fun anlagenEreignis(aktion: SpielAktion.AnlageErrichten) =
        SpielEreignis.NeutraleAnlageErrichtet(aktion.spieler, aktion.feld, aktion.anlage)

    /** Aktionen ohne expliziten Betrag definieren den neuen Zins in Prozent.
     * Beim Laden werden frühere Ereignisse mit ihren ursprünglichen Werten abgespielt. */
    private fun neuerZins(nennwert: Geld, punkte: Int, betrag: Geld?, gezeichnet: Boolean, konto: KontoId): Geld? {
        if (!gezeichnet) return betrag
        val aufgerundet = AnleihenAuswertung.zinsAufCent(nennwert, punkte)
        if (betrag == null) return aufgerundet.takeUnless {
            it == AnleihenAuswertung.zinszahlung(nennwert, punkte)
        }
        // Private Verträge älterer Clients erlaubten den abgerundeten Centbetrag.
        val bisherigerPrivatzins = konto != KontoId.Bank && betrag == AnleihenAuswertung.zinszahlung(nennwert, punkte)
        require(betrag == aufgerundet || bisherigerPrivatzins ||
            AnleihenAuswertung.zinsInBasispunkten(nennwert, betrag) == punkte) {
            "Zinssatz und Zinsbetrag passen nicht zusammen."
        }
        return betrag
    }

    private fun ereignisseFuer(
        zustand: SpielZustand,
        aktion: SpielAktion,
    ): List<SpielEreignis> {
        if (aktion == SpielAktion.ZugBeenden) return zugBeendenEreignisse(zustand)
        val antwortender = when (aktion) {
            is SpielAktion.WaffenstillstandAnnehmen -> aktion.spieler
            is SpielAktion.WaffenstillstandAblehnen -> aktion.spieler
            is SpielAktion.WaffenstillstandZurueckziehen -> aktion.spieler
            else -> null
        }
        if (antwortender != null) {
            require(aktion in WaffenstillstandsAuswertung.antworten(zustand, antwortender)) {
                "Diese Entscheidung ist für das Waffenstillstandsangebot nicht mehr zulässig."
            }
        }
        if (aktion is SpielAktion.ProzugVarianteAnwenden) {
            val plan = requireNotNull(ProzugAuswertung.plan(zustand)) {
                "Es ist kein Prozug aktiv."
            }
            require(plan.zugId == aktion.zugId) { "Die Prozug-Auswahl ist veraltet." }
            val variante = plan.varianten.singleOrNull {
                it.ausfuehrbar && it.schritte == aktion.schritte
            } ?: error("Die Prozug-Auswahl ist nicht mehr ausführbar.")
            val zug = requireNotNull(zustand.zugStatus)
            return buildList {
                variante.schritte.forEach { schritt ->
                    add(when (schritt) {
                        is SpielAktion.ProzugVariantenSchritt.Versorgen ->
                            SpielEreignis.VerwaltungsstandortVersorgt(aktion.zugId, schritt.ecke)
                        is SpielAktion.ProzugVariantenSchritt.Verarbeiten ->
                            SpielEreignis.VerarbeitungAusgefuehrt(aktion.zugId, schritt.feld, 1, schritt.zutat)
                    })
                }
                zug.prozug.verbindlichkeiten
                    .filter { it.id !in zug.prozug.beglicheneVerbindlichkeiten }
                    .forEach { add(SpielEreignis.VerbindlichkeitBeglichen(aktion.zugId, it.id)) }
                add(SpielEreignis.ProzugErfolgreichAbgeschlossen(aktion.zugId))
            }
        }
        if (aktion is SpielAktion.SchuldenstrichDurchfuehren) {
            val plan = de.teutonstudio.zentralbank.fachlogik.auswertung
                .ZahlungsfaehigkeitsAuswertung.plan(zustand, aktion.spieler)
            require(plan.automatischeAbwicklungNoetig && plan.schuldenstrichMoeglich) {
                "Ein Schuldenstrich ist nur nach festgestellter Zahlungsunfähigkeit zulässig."
            }
            return schuldenstrichEreignisse(zustand, aktion)
        }
        if (aktion is SpielAktion.FriedensvertragAnnehmen) {
            return friedensannahmeEreignisse(zustand, aktion)
        }
        if (aktion is SpielAktion.KriegKapitulieren) {
            return kapitulationsEreignisse(zustand, aktion)
        }
        if (aktion is SpielAktion.ZahlungsunfaehigkeitFeststellen) {
            val plan = de.teutonstudio.zentralbank.fachlogik.auswertung
                .ZahlungsfaehigkeitsAuswertung.plan(zustand, aktion.spieler)
            require(
                aktion.zugId == zustand.zugStatus?.zugId &&
                    plan.automatischeAbwicklungNoetig
            ) {
                "Der Spieler besitzt noch einen regulären Rettungsweg."
            }
            if (plan.schuldenstrichMoeglich) {
                return schuldenstrichEreignisse(
                    zustand,
                    SpielAktion.SchuldenstrichDurchfuehren(aktion.spieler),
                )
            }
            require(plan.ausscheidenNoetig) {
                "Die automatische Insolvenzabwicklung ist noch nicht entscheidbar."
            }
            return ausscheidenEreignisse(
                zustand,
                aktion.spieler,
                if (plan.hauptbahnhof != null) {
                    de.teutonstudio.zentralbank.fachlogik.modell.AusscheidensGrund
                        .HAUPTBAHNHOF_UNVERSORGT
                } else {
                    de.teutonstudio.zentralbank.fachlogik.modell.AusscheidensGrund.INSOLVENZ
                },
            )
        }
        return listOf(when (aktion) {
            is SpielAktion.LagerAktion -> SpielEreignis.LagerAktionAusgefuehrt(aktion)
            is SpielAktion.SpielerStilSetzen -> SpielEreignis.SpielerStilGesetzt(
                aktion.spieler,
                aktion.stil,
            )
            is SpielAktion.HauptbahnhofPlatzieren -> SpielEreignis.HauptbahnhofPlatziert(
                aktion.spieler,
                aktion.ecke,
            )
            is SpielAktion.StartaufstellungBestaetigen -> error("Die Startaufstellung wird als Stapel verarbeitet.")
            is SpielAktion.EckGebaeudeBauen -> SpielEreignis.EckGebaeudeGebaut(
                aktion.spieler,
                aktion.ecke,
                aktion.typ,
                aktion.seeanschluss,
            )
            is SpielAktion.EckGebaeudeAufwerten -> SpielEreignis.EckGebaeudeAufgewertet(
                aktion.spieler,
                aktion.ecke,
                aktion.zu,
            )
            is SpielAktion.SchieneBauen -> SpielEreignis.SchieneGebaut(
                aktion.spieler,
                aktion.kante,
            )
            is SpielAktion.AnlageErrichten -> anlagenEreignis(aktion)
            is SpielAktion.BelegungAbreissen -> SpielEreignis.KartenBelegungEntfernt(
                aktion.spieler,
                aktion.ort,
                KartenAenderungsGrund.SPIELERAKTION,
                schienenerstattung = aktion.ort is de.teutonstudio.zentralbank.fachlogik.modell.KartenOrt.Kante,
            )
            is SpielAktion.FrachtschiffBauen -> SpielEreignis.FrachtschiffGebaut(aktion.spieler, aktion.hafen)
            is SpielAktion.SeewegEinrichten -> SpielEreignis.SeewegEingerichtet(
                id = aktion.frachter?.also { require(zustand.mk3) } ?: "seeweg-${zustand.naechsteSeewegNummer}",
                spieler = aktion.spieler,
                hafenA = aktion.hafenA,
                hafenB = aktion.hafenB,
                richtung = aktion.richtung,
            )
            is SpielAktion.SeewegEntfernen -> SpielEreignis.SeewegEntfernt(
                aktion.spieler,
                aktion.id,
            )
            is SpielAktion.Offshore -> SpielEreignis.OffshoreAusgefuehrt(aktion)
            is SpielAktion.KriegsEinheitBauen -> SpielEreignis.KriegsEinheitGebaut(
                id = "einheit-${zustand.naechsteEinheitenNummer}",
                spieler = aktion.spieler,
                typ = aktion.typ,
                kante = aktion.kante,
            )
            is SpielAktion.KriegsEinheitEinsetzen -> SpielEreignis.KriegsEinheitEingesetzt(
                id = "einheit-${zustand.naechsteEinheitenNummer}",
                spieler = aktion.spieler,
                gegner = aktion.gegner,
                typ = aktion.typ,
                ort = aktion.ort,
            )
            is SpielAktion.KriegsEinheitBewegen, is SpielAktion.KriegsEinheitenBewegen ->
                bewegungsEreignis(zustand, aktion)
            is SpielAktion.VerwaltungsruineReparieren ->
                SpielEreignis.VerwaltungsruineRepariert(aktion.spieler, aktion.ecke)
            is SpielAktion.VerwaltungsruineAbreissen ->
                SpielEreignis.VerwaltungsruineAbgerissen(aktion.spieler, aktion.ecke)
            is SpielAktion.AnleiheEmittieren -> SpielEreignis.AnleiheEmittiert(
                anleihe = Anleihe(
                    id = AnleiheId("anleihe-${zustand.naechsteAnleiheNummer}"),
                    emittent = aktion.spieler,
                    nennwert = aktion.nennwert,
                    zinsBasispunkte = aktion.zinsBasispunkte,
                    laufzeitRunden = aktion.laufzeitRunden,
                    zinsbetrag = neuerZins(aktion.nennwert, aktion.zinsBasispunkte, aktion.zinsbetrag,
                        aktion.zeichnung != null, aktion.erwerber),
                    emittentenZeichen = aktion.zeichnung?.emittent.orEmpty(),
                    emissionsRunde = zustand.rundenzähler,
                ),
                erwerber = aktion.erwerber,
                erloes = aktion.erloes,
                mitStandortbonus = aktion.erwerber == KontoId.Bank,
                unterschriften = aktion.zeichnung?.vertrag,
            )
            is SpielAktion.AnleiheFreiwilligZurueckkaufen -> {
                require(!zustand.mk3 || aktion.unterschriften != null) {
                    "Für den Rückkauf müssen Verkäufer und Käufer unterschreiben."
                }
                SpielEreignis.AnleiheFreiwilligZurueckgekauft(
                    aktion.anleihe,
                    aktion.spieler,
                    aktion.preis,
                    aktion.unterschriften,
                )
            }
            is SpielAktion.AnleiheAufstocken -> {
                val alt = zustand.anleihen[aktion.alteAnleihe]
                    ?: error("Unbekannte Anleihe: ${aktion.alteAnleihe.wert}")
                val differenz = aktion.neuerNennwert - alt.nennwert
                val glaeubiger = AnleihenAuswertung.besitzer(zustand, alt.id)
                    ?: error("Die alte Anleihe besitzt keinen Gläubiger.")
                SpielEreignis.AnleiheAufgestockt(
                    alteAnleihe = alt.id,
                    neueAnleihe = Anleihe(
                        id = AnleiheId("anleihe-${zustand.naechsteAnleiheNummer}"),
                        emittent = aktion.spieler,
                        nennwert = aktion.neuerNennwert,
                        zinsbetrag = neuerZins(aktion.neuerNennwert, aktion.zinsBasispunkte, aktion.zinsbetrag,
                            aktion.zeichnung != null, glaeubiger),
                        emittentenZeichen = aktion.zeichnung?.emittent.orEmpty(),
                        zinsBasispunkte = aktion.zinsBasispunkte,
                        laufzeitRunden = aktion.laufzeitRunden,
                        emissionsRunde = zustand.rundenzähler,
                    ),
                    glaeubiger = glaeubiger,
                    mitStandortbonus = glaeubiger == KontoId.Bank,
                    unterschriften = aktion.zeichnung?.vertrag,
                    liquiditaetsDifferenz = differenz,
                )
            }
            is SpielAktion.SchuldenstrichDurchfuehren -> error(
                "Wird als mehrstufige Regelfolge aufgelöst.",
            )
            is SpielAktion.HandelsangebotErstellen -> SpielEreignis.HandelsangebotErstellt(
                HandelsAngebot(
                    id = HandelsAngebotId(zustand.naechsteAngebotsNummer),
                    anbieter = aktion.spieler,
                    empfaenger = aktion.empfaenger,
                    angeboteneRohstoffe = aktion.angeboteneRohstoffe,
                    geforderteRohstoffe = aktion.geforderteRohstoffe,
                    angebotenerGeldbetrag = aktion.angebotenerGeldbetrag,
                    geforderterGeldbetrag = aktion.geforderterGeldbetrag,
                    mindestabnahme = aktion.mindestabnahme,
                    gegenangebotZu = aktion.gegenangebotZu,
                    kuerzel = aktion.kuerzel,
                    bereich = aktion.bereich,
                    erstelltInZug = requireNotNull(zustand.zugStatus).zugId,
                    erstelltInRunde = zustand.rundenzähler,
                ),
            )
            is SpielAktion.HandelsangebotAnnehmen -> SpielEreignis.HandelsangebotAngenommen(
                aktion.angebot,
                aktion.spieler,
                aktion.teilmenge,
                aktion.kuerzel,
            )
            is SpielAktion.HandelsangebotAblehnen -> {
                // Alte Ereignisse bleiben abspielbar. Neue Ablehnungen dürfen keine öffentliche Offerte schließen.
                require(!zustand.mk3 || zustand.handelsAngebote.none { it.id == aktion.angebot && it.empfaenger == null }) {
                    "Ein öffentliches Angebot kann nur der Anbieter zurückziehen."
                }
                SpielEreignis.HandelsangebotAbgelehnt(aktion.angebot, aktion.spieler)
            }
            is SpielAktion.HandelsangebotZurueckziehen ->
                SpielEreignis.HandelsangebotZurueckgezogen(aktion.angebot, aktion.spieler)
            is SpielAktion.AnleihenangebotErstellen -> SpielEreignis.AnleihenangebotErstellt(
                AnleihenAngebot(
                    id = AnleihenAngebotId(zustand.naechsteAngebotsNummer),
                    verkaeuferZeichen = aktion.verkaeuferZeichen,
                    anbieter = aktion.spieler,
                    empfaenger = aktion.empfaenger,
                    anleihe = aktion.anleihe,
                    preis = aktion.preis,
                    erstelltInZug = requireNotNull(zustand.zugStatus).zugId,
                    erstelltInRunde = zustand.rundenzähler,
                ),
            )
            is SpielAktion.AnleihenangebotAnnehmen -> SpielEreignis.AnleihenangebotAngenommen(
                aktion.angebot,
                aktion.spieler,
                aktion.kaeuferZeichen,
            )
            is SpielAktion.AnleihenangebotAblehnen -> SpielEreignis.AnleihenangebotAbgelehnt(
                aktion.angebot,
                aktion.spieler,
            )
            is SpielAktion.AnleihenangebotZurueckziehen ->
                SpielEreignis.AnleihenangebotZurueckgezogen(aktion.angebot, aktion.spieler)
            is SpielAktion.ProzugBeginnen -> SpielEreignis.ProzugBegonnen(aktion.zugId)
            is SpielAktion.VerarbeitungAusfuehren -> SpielEreignis.VerarbeitungAusgefuehrt(
                zugId = aktion.zugId,
                feld = aktion.feld,
                laeufe = aktion.laeufe,
                zutat = aktion.zutat,
            )
            is SpielAktion.VerwaltungsstandortVersorgen ->
                SpielEreignis.VerwaltungsstandortVersorgt(aktion.zugId, aktion.ecke)
            is SpielAktion.VerbindlichkeitBegleichen ->
                SpielEreignis.VerbindlichkeitBeglichen(aktion.zugId, aktion.verbindlichkeit)
            is SpielAktion.ProzugVarianteAnwenden -> error(
                "Wird als mehrstufige Regelfolge aufgelöst.",
            )
            is SpielAktion.ProzugAbschliessen ->
                SpielEreignis.ProzugErfolgreichAbgeschlossen(aktion.zugId)
            is SpielAktion.ZahlungsunfaehigkeitFeststellen -> error(
                "Wird als mehrstufige Regelfolge aufgelöst.",
            )
            SpielAktion.ZugBeenden -> error("Wird als mehrstufige Regelfolge aufgelöst.")
            is SpielAktion.WarenkorbAendern -> SpielEreignis.WarenkorbGeaendert(aktion.warenkorb)
            is SpielAktion.RohstoffHandeln -> SpielEreignis.RohstoffHandel(
                kaeufer = aktion.kaeufer,
                verkaeufer = aktion.verkaeufer,
                rohstoff = aktion.rohstoff,
                menge = aktion.menge,
                preis = aktion.preis,
            )
            is SpielAktion.MitAuslandHandeln -> SpielEreignis.AuslandsHandel(
                mengenpreis = true,
                spieler = aktion.spieler,
                rohstoff = aktion.rohstoff,
                menge = aktion.menge,
                preis = aktion.preis,
                art = aktion.art,
            )
            is SpielAktion.KriegErklaeren -> {
                val zug = requireNotNull(zustand.zugStatus) {
                    "Eine Kriegserklärung setzt einen aktiven Zug voraus."
                }
                require(zustand.aktiverSpieler == aktion.aggressor && zug.spieler == aktion.aggressor) {
                    "Nur der aktuell am Zug befindliche Spieler darf als Aggressor Krieg erklären."
                }
                require(zug.phase != ZugPhase.Prozug) {
                    "Kriegserklärungen sind nur im Epizug zulässig."
                }
                SpielEreignis.KriegErklaert(
                    krieg = de.teutonstudio.zentralbank.fachlogik.modell.KriegId(
                        "krieg-${zustand.naechsteKriegNummer}",
                    ),
                    aggressor = aktion.aggressor,
                    verteidiger = aktion.verteidiger,
                )
            }
            is SpielAktion.KriegsAllianzBeitreten -> SpielEreignis.KriegsAllianzBeigetreten(
                aktion.krieg,
                aktion.spieler,
                aktion.seite,
            )
            is SpielAktion.WaffenstillstandAnbieten -> {
                require(zustand.aktiverSpieler == aktion.spieler || zustand.aktiverSpieler == aktion.gegner) {
                    "Der aktive Spieler muss am Waffenstillstandsangebot beteiligt sein."
                }
                SpielEreignis.WaffenstillstandAngeboten(aktion.krieg, aktion.spieler, aktion.gegner)
            }
            is SpielAktion.WaffenstillstandAnnehmen -> SpielEreignis.WaffenstillstandGeschlossen(
                aktion.krieg,
                SpielerPaar.aus(aktion.spieler, aktion.von),
                aktion.spieler,
            )
            is SpielAktion.WaffenstillstandAblehnen ->
                SpielEreignis.WaffenstillstandAbgelehnt(aktion.krieg, aktion.von, aktion.spieler)
            is SpielAktion.WaffenstillstandZurueckziehen ->
                SpielEreignis.WaffenstillstandZurueckgezogen(aktion.krieg, aktion.spieler, aktion.an)
            is SpielAktion.KriegKapitulieren -> SpielEreignis.KriegKapituliert(
                aktion.krieg,
                aktion.spieler,
            )
            is SpielAktion.KriegsurkundeBeantworten -> SpielEreignis.KriegsurkundeBeantwortet(
                aktion.spieler, aktion.vertrag, aktion.fassung, aktion.ablehnen, aktion.zeichen)
            is SpielAktion.FriedensvertragVorschlagen -> {
                require(aktion.vertrag.angenommenVon == setOf(aktion.spieler)) {
                    "Ein neuer Friedensvorschlag darf nur vom handelnden Spieler vorab angenommen sein."
                }
                require(aktion.spieler in aktion.vertrag.beteiligteSpieler) {
                    "Nur ein Vertragsbeteiligter darf Frieden vorschlagen."
                }
                SpielEreignis.FriedensvertragVorgeschlagen(aktion.vertrag)
            }
            is SpielAktion.FriedensvertragAnnehmen -> error(
                "Wird als mehrstufige Regelfolge aufgelöst.",
            )
            is SpielAktion.UnabhaengigenFriedenSchliessen -> {
                val konflikt = zustand.konflikte.single { it.id == aktion.krieg }
                val vertrag = de.teutonstudio.zentralbank.fachlogik.modell.Friedensvertrag(
                    id = FriedensvertragId("frieden-${zustand.naechsteFriedensvertragNummer}"),
                    krieg = konflikt.id,
                    beteiligteSpieler = setOf(aktion.spieler, aktion.gegner),
                    unentschiedeneTeilnehmer = setOf(aktion.spieler, aktion.gegner),
                    ausscheidendeTeilnehmer = setOf(aktion.spieler),
                    angenommenVon = setOf(aktion.spieler, aktion.gegner),
                    abgeschlossenInRunde = zustand.rundenzähler,
                )
                SpielEreignis.FriedensvertragAbgeschlossen(vertrag)
            }
            is SpielAktion.RessourcenUebertragen -> SpielEreignis.RessourcenUebertragen(
                aktion.spieler,
                aktion.empfaenger,
                aktion.rohstoffe,
                aktion.geld,
            )
        })
    }

    private fun SpielEreignis.KriegsEinheitenBewegt.einzeln() =
        SpielEreignis.KriegsEinheitBewegt(spieler, ids.single(), weg, unterBruecken)

    private fun bewegungsEreignis(zustand: SpielZustand, aktion: SpielAktion): SpielEreignis = when (aktion) {
        is SpielAktion.KriegsEinheitBewegen ->
            TruppenWege.bewegung(zustand, aktion.spieler, listOf(aktion.id), aktion.naechsteKante).einzeln()
        is SpielAktion.KriegsEinheitenBewegen ->
            TruppenWege.bewegung(zustand, aktion.spieler, aktion.ids.sorted(), aktion.naechsteKante)
        else -> error("Keine Bewegungsaktion.")
    }

    private fun bewegungsSchritt(
        zustand: SpielZustand,
        aktion: SpielAktion,
    ): SpielSchrittErgebnis {
        val bewegung = bewegungsEreignis(zustand, aktion)
        val ereignisse = mutableListOf<SpielEreignis>(bewegung)
        var zwischenzustand = SpielRegelwerk.wendeAn(zustand, bewegung).getOrThrow()
        val bewegteIds = when (aktion) {
            is SpielAktion.KriegsEinheitBewegen -> setOf(aktion.id)
            is SpielAktion.KriegsEinheitenBewegen -> aktion.ids.toSet()
            else -> emptySet()
        }
        val bewegte = requireNotNull(zwischenzustand.karte).belegung.kriegseinheiten
            .filter { it.id in bewegteIds }
        if (bewegte.isEmpty()) return SpielSchrittErgebnis(zwischenzustand, ereignisse)
        val besitzer = bewegte.first().besitzer
        val typ = bewegte.first().typ
        val ziel = bewegte.first().position
        val gegner = zwischenzustand.karte!!.belegung.kriegseinheiten
            .filter { it.position == ziel && it.typ == typ && it.besitzer != besitzer }
            .map { it.besitzer }
            .distinct()
            .sortedBy { it.wert }
        gegner.forEach { verteidiger ->
            val einheiten = requireNotNull(zwischenzustand.karte).belegung.kriegseinheiten
            val anzahlA = einheiten.count { it.position == ziel && it.typ == typ && it.besitzer == besitzer }
            val anzahlV = einheiten.count {
                it.position == ziel && it.typ == typ && it.besitzer == verteidiger
            }
            if (anzahlA == 0 || anzahlV == 0) return@forEach
            val (nachA, nachV) = de.teutonstudio.zentralbank.fachlogik.regelwerk
                .KonfliktRegelwerk.ueberlebendeTruppen(anzahlA, anzahlV)
            val kampf = SpielEreignis.KampfAufgeloest(
                angreifer = besitzer,
                verteidiger = verteidiger,
                typ = typ,
                kante = ziel,
                angreiferVorher = anzahlA,
                verteidigerVorher = anzahlV,
                angreiferNachher = nachA,
                verteidigerNachher = nachV,
            )
            ereignisse += kampf
            zwischenzustand = SpielRegelwerk.wendeAn(zwischenzustand, kampf).getOrThrow()
        }
        val angrenzendeStandorte = requireNotNull(zwischenzustand.karte).belegung.eckenNachPosition
        for (ecke in listOf(ziel.anfang, ziel.ende).filter { it in angrenzendeStandorte }) {
            val ereignis = SpielEreignis.BelagerungAktualisiert(ecke)
            ereignisse += ereignis
            zwischenzustand = SpielRegelwerk.wendeAn(zwischenzustand, ereignis).getOrThrow()
        }
        return SpielSchrittErgebnis(zwischenzustand, ereignisse)
    }

    private fun aktualisiereBelagerungen(
        vorher: SpielZustand,
        schritt: SpielSchrittErgebnis,
    ): SpielSchrittErgebnis {
        val nachher = schritt.zustand
        val karte = nachher.karte ?: return schritt
        val alt = vorher.karte?.belegung ?: return schritt
        val neu = karte.belegung
        if (alt.kanten === neu.kanten && alt.ecken === neu.ecken &&
            alt.kriegseinheiten === neu.kriegseinheiten && vorher.konflikte == nachher.konflikte
        ) return schritt
        if (nachher.belagerungen.isEmpty() && neu.kriegseinheiten.none { it.typ == KriegsEinheitTyp.PANZER }) {
            return schritt
        }

        // Nur Standorte an einer Panzerkante oder mit bestehender Belagerung
        // können durch Änderungen an Gleisen, Einheiten oder Konflikten betroffen sein.
        val bisher = nachher.belagerungen.associateBy { it.standort }
        val standorte = sortedSetOf<KartenEcke>()
        standorte += bisher.keys
        neu.kriegseinheiten.filter { it.typ == KriegsEinheitTyp.PANZER }.forEach {
            standorte += it.position.anfang
            standorte += it.position.ende
        }
        val aktualisierungen = standorte.mapNotNull { ecke ->
            val standort = neu.eckenNachPosition[ecke]
            val besitzer = standort?.besitzer
            val beteiligte = if (besitzer == null) emptyMap() else
                ErreichbarkeitsAuswertung.blockierendePanzerNachSpieler(karte, ecke, besitzer, nachher.konflikte)
            val alteBelagerung = bisher[ecke]
            val alteBeteiligte = alteBelagerung?.beteiligteBelagerer.orEmpty()
            if (alteBeteiligte == beteiligte && (alteBelagerung == null || alteBelagerung.verteidiger == besitzer)) {
                null
            } else SpielEreignis.BelagerungAktualisiert(ecke)
        }
        if (aktualisierungen.isEmpty()) return schritt
        val stand = aktualisierungen.fold(nachher) { zustand, ereignis ->
            SpielRegelwerk.wendeAn(zustand, ereignis).getOrThrow()
        }
        return SpielSchrittErgebnis(stand, schritt.ereignisse + aktualisierungen)
    }

    private fun schuldenstrichEreignisse(
        zustand: SpielZustand,
        aktion: SpielAktion.SchuldenstrichDurchfuehren,
    ): List<SpielEreignis> {
        val betrag = zustand.anleihen.values
            .filter {
                it.emittent == aktion.spieler &&
                    AnleihenAuswertung.besitzer(zustand, it.id) != KontoId.Spieler(aktion.spieler)
            }
            .fold(Geld.NULL) { summe, anleihe -> summe + anleihe.nennwert }
        return buildList {
            if (betrag > Geld.NULL) {
                add(
                    SpielEreignis.ZentralbankgeldGeschoepft(
                        spieler = aktion.spieler,
                        betrag = betrag,
                        grund = "SCHULDENSTRICH_ANLEIHENRUECKKAUF",
                    ),
                )
            }
            add(SpielEreignis.Schuldenstrich(aktion.spieler, aktion.entfernteBahnwege))
        }
    }

    private fun ausscheidenEreignisse(
        zustand: SpielZustand,
        spieler: SpielerId,
        grund: de.teutonstudio.zentralbank.fachlogik.modell.AusscheidensGrund,
    ): List<SpielEreignis> {
        val vorherigeRunde = zustand.rundenzähler
        val ereignisse = mutableListOf<SpielEreignis>(SpielEreignis.SpielerAusgeschieden(spieler, grund))
        var zwischenzustand = SpielRegelwerk.wendeAn(zustand, ereignisse.last()).getOrThrow()
        SpielEndeAuswertung.ergebnisFallsBeendet(zwischenzustand)?.let { ergebnis ->
            ereignisse += SpielEreignis.PartieBeendet(ergebnis)
            return ereignisse
        }
        if (zustand.dualzugRegelnAktiv) return ereignisse
        if (zwischenzustand.rundenzähler > vorherigeRunde) {
            zwischenzustand = rundenwechsel(zwischenzustand, ereignisse)
            if (zwischenzustand.ergebnis != null) return ereignisse
        }
        val zug = requireNotNull(zwischenzustand.zugStatus)
        if (automatischenProzugBeginnen) ereignisse += SpielEreignis.ProzugBegonnen(zug.zugId)
        return ereignisse
    }

    private fun friedensannahmeEreignisse(
        zustand: SpielZustand,
        aktion: SpielAktion.FriedensvertragAnnehmen,
    ): List<SpielEreignis> {
        val vertrag = zustand.friedensvertraege.singleOrNull { it.id == aktion.vertrag }
            ?: error("Unbekannter Friedensvertrag: ${aktion.vertrag.wert}")
        val angenommen = vertrag.angenommenVon + aktion.spieler
        val aktualisiert = vertrag.copy(angenommenVon = angenommen)
        val annahme = SpielEreignis.FriedensvertragAngenommen(aktion.vertrag, aktion.spieler)
        if (!angenommen.containsAll(vertrag.beteiligteSpieler)) return listOf(annahme)

        val abschluss = SpielEreignis.FriedensvertragAbgeschlossen(
            aktualisiert.copy(abgeschlossenInRunde = zustand.rundenzähler),
        )
        val nachAnnahme = SpielRegelwerk.wendeAn(zustand, annahme).getOrThrow()
        val nachAbschluss = SpielRegelwerk.wendeAn(nachAnnahme, abschluss).getOrThrow()
        return listOf(annahme, abschluss) + friedensfolgenEreignisse(nachAbschluss)
    }

    private fun kapitulationsEreignisse(
        zustand: SpielZustand,
        aktion: SpielAktion.KriegKapitulieren,
    ): List<SpielEreignis> {
        if (zustand.konflikte.single { it.id == aktion.krieg }.istAlliierter(aktion.spieler))
            return listOf(SpielEreignis.AllianzVerlassen(aktion.krieg, aktion.spieler))
        val kapitulation = SpielEreignis.KriegKapituliert(aktion.krieg, aktion.spieler)
        val nachKapitulation = SpielRegelwerk.wendeAn(zustand, kapitulation).getOrThrow()
        return listOf(kapitulation) + friedensfolgenEreignisse(nachKapitulation)
    }

    /** Automatischer Schuldenstrich ist erst nach dem Ausscheiden aus allen Kriegen zulässig. */
    private fun friedensfolgenEreignisse(start: SpielZustand): List<SpielEreignis> {
        val ereignisse = mutableListOf<SpielEreignis>()
        var zwischenzustand = start
        val kandidaten = start.friedensvertraege
            .flatMap { vertrag -> vertrag.schuldenstrichDanach.sortedBy { it.wert }.map { vertrag to it } }
            .filter { (vertrag, spieler) ->
                vertrag.entstehendeAnleihen.any { id ->
                    zwischenzustand.anleihen[id]?.emittent == spieler
                }
            }
            .map { it.second }
            .distinct()

        for (spieler in kandidaten) {
            if (zwischenzustand.ergebnis != null ||
                zwischenzustand.konflikte.any { spieler in it.teilnehmer }
            ) continue
            val herabstufbar = zwischenzustand.karte?.belegung?.ecken.orEmpty().any {
                it.besitzer == spieler &&
                    it.typ != de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp.HAUPTBAHNHOF
            }
            if (herabstufbar) {
                schuldenstrichEreignisse(
                    zwischenzustand,
                    SpielAktion.SchuldenstrichDurchfuehren(spieler),
                ).forEach { ereignis ->
                    ereignisse += ereignis
                    zwischenzustand = SpielRegelwerk.wendeAn(zwischenzustand, ereignis).getOrThrow()
                }
            } else {
                val ausgeschieden = SpielEreignis.SpielerAusgeschieden(
                    spieler,
                    de.teutonstudio.zentralbank.fachlogik.modell.AusscheidensGrund.KRIEGSFOLGE,
                )
                ereignisse += ausgeschieden
                zwischenzustand = SpielRegelwerk.wendeAn(zwischenzustand, ausgeschieden).getOrThrow()
                SpielEndeAuswertung.ergebnisFallsBeendet(zwischenzustand)?.let { ergebnis ->
                    val ende = SpielEreignis.PartieBeendet(ergebnis)
                    ereignisse += ende
                    zwischenzustand = SpielRegelwerk.wendeAn(zwischenzustand, ende).getOrThrow()
                }
            }
        }
        return ereignisse
    }

    private fun zugBeendenEreignisse(zustand: SpielZustand): List<SpielEreignis> {
        WaffenstillstandsAuswertung.zugabschlussSperre(zustand)?.let(::error)
        val vorherigeRunde = zustand.rundenzähler
        val vorherigeZugId = zustand.zugStatus?.zugId
        val ereignisse = mutableListOf<SpielEreignis>(SpielEreignis.ZugBeendet)
        var zwischenzustand = SpielRegelwerk.wendeAn(zustand, ereignisse.last()).getOrThrow()
        val zugHatGewechselt = zwischenzustand.zugStatus?.zugId != vorherigeZugId
        if (!zugHatGewechselt) return ereignisse

        // Der Preisstand gehört fachlich zum gerade abgeschlossenen Zug, nicht zur
        // nachfolgenden Runde.  Dadurch ist die Historie auch bei Reconnects nur
        // einmal im Ereignisverlauf vorhanden und nie eine UI-Prognose.
        val abgeschlossenerZug = requireNotNull(zustand.zugStatus)
        val sitz = zustand.spieler.indexOfFirst { it.id == abgeschlossenerZug.spieler }
        check(sitz >= 0) { "Der aktive Spieler besitzt keinen kanonischen Sitzplatz." }
        val preisstand = SpielEreignis.PreisstandNachZugGespeichert(
            zeitpunkt = de.teutonstudio.zentralbank.fachlogik.modell.PreisZeitpunkt(
                runde = vorherigeRunde,
                spielerSitz = sitz,
                sitzeInDerRunde = zustand.spieler.size,
                zugId = abgeschlossenerZug.zugId,
            ),
            marktpreise = zustand.marktpreise.filterValues { it > Geld.NULL },
        )
        ereignisse += preisstand
        if (zustand.dualzugRegelnAktiv) return ereignisse
        zwischenzustand = SpielRegelwerk.wendeAn(zwischenzustand, preisstand).getOrThrow()

        if (zwischenzustand.rundenzähler > vorherigeRunde) {
            zwischenzustand = rundenwechsel(zwischenzustand, ereignisse)
            if (zwischenzustand.ergebnis != null) return ereignisse
        }
        direktangeboteAblaufen(zwischenzustand, abgeschlossenerZug.zugId)?.let(ereignisse::add)
        val naechsterZug = requireNotNull(zwischenzustand.zugStatus)
        if (automatischenProzugBeginnen) ereignisse += SpielEreignis.ProzugBegonnen(naechsterZug.zugId)
        return ereignisse
    }

    private fun vervollstaendigeZugwechsel(
        vorher: SpielZustand,
        schritt: SpielSchrittErgebnis,
    ): SpielSchrittErgebnis {
        var stand = schritt.zustand
        val ereignisse = schritt.ereignisse.toMutableList()
        if (stand.rundenzähler > vorher.rundenzähler && stand.rundenwerte.none { it.runde == stand.rundenzähler }) {
            stand = rundenwechsel(stand, ereignisse)
        }
        // Auch bei außerplanmäßigen Zugwechseln (z. B. Ausscheiden) freigeben.
        // Der Rundenwechsel hat die älteren Angebote bereits abgerechnet.
        direktangeboteAblaufen(stand, requireNotNull(vorher.zugStatus).zugId)?.let { ablauf ->
            stand = SpielRegelwerk.wendeAn(stand, ablauf).getOrThrow()
            ereignisse += ablauf
        }
        val zug = stand.zugStatus
        if (automatischenProzugBeginnen && zug != null && !zug.prozug.begonnen) {
            val beginn = SpielEreignis.ProzugBegonnen(zug.zugId)
            stand = SpielRegelwerk.wendeAn(stand, beginn).getOrThrow()
            ereignisse += beginn
        }
        return SpielSchrittErgebnis(stand, ereignisse)
    }

    private fun rundenwechsel(
        start: SpielZustand,
        ereignisse: MutableList<SpielEreignis>,
    ): SpielZustand {
        var stand = start
        fun buche(ereignis: SpielEreignis) {
            ereignisse += ereignis
            stand = SpielRegelwerk.wendeAn(stand, ereignis).getOrThrow()
        }
        ablaufereignis(stand)?.let(::buche)
        val standorte = stand.karte?.belegung?.ecken.orEmpty()
            .filter { it.zustand != BauwerkZustand.ZERSTOERT }
            .map { it.position }.sorted()
        for (ecke in standorte) {
            buche(SpielEreignis.BelagerungAktualisiert(ecke, rundeFortschreiben = true))
        }
        val vorSiegen = stand
        for (krieg in stand.offeneSiege.map { it.krieg }.distinct().sortedBy { it.wert }) {
            buche(SpielEreignis.BelagerungGewonnen(krieg))
        }
        if (vorSiegen.konflikte != stand.konflikte) {
            // Der Frieden kann Einschließungen an weiteren Standorten sofort beenden.
            val folge = aktualisiereBelagerungen(vorSiegen, SpielSchrittErgebnis(stand, emptyList()))
            ereignisse += folge.ereignisse
            stand = folge.zustand
        }
        val werte = RundenAuswertung.naechsteRundenwerte(stand)
        buche(SpielEreignis.RundeBegonnen(werte.runde, werte.marktpreise, werte.leitzins, werte.preisinflation,
            mengengewichtet = stand.einzelzug))
        return stand
    }

    private fun direktangeboteAblaufen(stand: SpielZustand, zugId: Long): SpielEreignis.AngeboteAbgelaufen? {
        val befristet = stand.handelsAngebote.filter { a ->
            a.status == HandelsAngebotStatus.OFFEN && a.empfaenger != null && a.erstelltInZug <= zugId &&
                stand.spieler.any { it.id == a.anbieter && it.steuerung == de.teutonstudio.zentralbank.fachlogik.modell.SpielerSteuerung.BOT }
        }.map { it.id }
        return if (befristet.isEmpty()) null else SpielEreignis.AngeboteAbgelaufen(befristet, emptyList())
    }

    private fun ablaufereignis(zustand: SpielZustand): SpielEreignis.AngeboteAbgelaufen? {
        val handel = zustand.handelsAngebote.filter {
            it.status == HandelsAngebotStatus.OFFEN && it.erstelltInRunde < zustand.rundenzähler
        }.map { it.id }
        val anleihen = zustand.anleihenAngebote.filter {
            it.status == HandelsAngebotStatus.OFFEN && it.erstelltInRunde < zustand.rundenzähler
        }.map { it.id }
        return if (handel.isEmpty() && anleihen.isEmpty()) {
            null
        } else {
            SpielEreignis.AngeboteAbgelaufen(
                handelsangebote = handel,
                anleihenangebote = anleihen,
            )
        }
    }
}
