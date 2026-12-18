package de.teutonstudio.zentralbank.fachlogik.auswertung

import de.teutonstudio.zentralbank.fachlogik.ablauf.SpielAblauf
import de.teutonstudio.zentralbank.fachlogik.planung.Einzelzug
import de.teutonstudio.zentralbank.fachlogik.planung.PhasenPlan
import de.teutonstudio.zentralbank.fachlogik.planung.PlanEintrag
import de.teutonstudio.zentralbank.fachlogik.planung.Zugposten
import de.teutonstudio.zentralbank.fachlogik.beobachtung.Bankrahmen
import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.engine.StandardSpielEngine
import de.teutonstudio.zentralbank.fachlogik.ereignis.SpielEreignis
import de.teutonstudio.zentralbank.fachlogik.modell.*
import de.teutonstudio.zentralbank.fachlogik.modell.EckGebaeudeTyp.*
import de.teutonstudio.zentralbank.fachlogik.regelwerk.SpielRegelwerk
import de.teutonstudio.zentralbank.fachlogik.regelwerk.ProzugRegelwerk
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class BankStandortTest {
    private val anna = SpielerId("anna")
    private val bert = SpielerId("bert")
    private val engine = StandardSpielEngine()
    private fun ecke(x: Int) = KartenEcke(2 * x, 0)
    private fun feld(x: Int) = KartenFeld(0, x, DreieckHaelfte.UNTEN)
    private fun start(
        banken: List<Int>,
        vararg anschluesse: Pair<Int, EckGebaeudeTyp>,
    ): SpielZustand {
        val hex = KartenHexagon(radius = 8)
        return SpielZustand(
            spieler = listOf(Spieler(anna, "Anna"), Spieler(bert, "Bert", geldkonto = Geld.mark(100))),
            bankUndOffshoreRegelnAktiv = true, rundenzähler = 1,
            karte = Spielkarte(id = "filialen", name = "Filialen", hexagon = hex, gitterringe = true,
                gelaendefelder = hex.felder().map { GelaendeFeld(it, GelaendeTyp.EBENE) },
                belegung = KartenBelegung(
                    ecken = listOf(EckBelegung(ecke(0), HAUPTBAHNHOF, anna)) +
                        anschluesse.map { (x, typ) -> EckBelegung(ecke(x), typ, anna) },
                    kanten = (0..6).map { KantenBelegung(KartenKante(ecke(it), ecke(it + 1)), erbautVon = anna) },
                    felder = banken.map { FeldBelegung(feld(it), FeldAnlage.Geschaeftsbank) })),
            marktpreise = Rohstoff.entries.associateWith { Geld.mark(20) },
            zugStatus = ZugStatus(1, anna, ZugPhase.Prozug, ProzugStatus(begonnen = true)))
    }
    private fun emission(dauer: Int) = SpielAktion.AnleiheEmittieren(anna, Geld.mark(2), 500, dauer)
    private fun SpielZustand.kauf(dauer: Int) = engine.anwenden(this, emission(dauer)).getOrThrow().zustand
    private fun SpielZustand.belagert(x: Int): SpielZustand {
        val vorher = requireNotNull(karte)
        return copy(karte = vorher.copy(belegung = vorher.belegung.copy(ecken = vorher.belegung.ecken.map {
            if (it.position == ecke(x)) it.copy(zustand = BauwerkZustand.BELAGERT) else it
        })))
    }

    @Test fun prozentzinsWirdAufDenNaechstenCentAufgerundet() {
        assertEquals(Geld.cent(201), AnleihenAuswertung.zinsAufCent(Geld.cent(10025), 200))
        assertEquals(Geld.cent(200), AnleihenAuswertung.zinsAufCent(Geld.mark(100), 200))
        assertEquals(199, AnleihenAuswertung.zinsInBasispunkten(Geld.cent(10025), Geld.cent(200)))
        assertEquals(200, AnleihenAuswertung.zinsInBasispunkten(Geld.cent(10025), Geld.cent(201)))
    }

    @Test fun gezeichneteBankanleiheBehaeltAufgerundetenMindestzinsImVertrag() {
        val s = start(listOf(5)).copy(leitzins = Basispunkte(200))
        val emission = SpielAktion.AnleiheEmittieren(anna, Geld.cent(125), 200, 2,
            zeichnung = AnleiheZeichnung("Anna", AnleiheUnterschriften("Anna", AnleiheUnterschriften.BANK)))
        assertTrue(engine.anwenden(s, emission.copy(zinsbetrag = Geld.cent(2))).isFailure)
        val neu = engine.anwenden(s, emission).getOrThrow().zustand
        assertEquals(Geld.cent(3), neu.anleiheVertraege.single().anleihe.zinsbetrag)
        assertEquals(Geld.cent(3), AnleihenAuswertung.zinszahlung(neu.anleihen.values.single()))
    }

    @Test fun abloesungStreichtAltzinsUndVerzinstDasNeuePapierErstAbNaechsterRunde() {
        val alt = start(listOf(5)).kauf(2)
        val nummer = alt.bankAnleihen.single()
        val basis = alt.copy(aktiverSpieler = anna, rundenzähler = 2,
            zugStatus = ZugStatus(2, anna, ZugPhase.Zug)).neuesRegelprofil()
        val begonnen = engine.anwenden(basis, SpielAktion.ProzugBeginnen(2)).getOrThrow().zustand
        val papier = begonnen.anleihen.getValue(nummer)
        val sicht = BeobachtungsAuswertung.fuerSpieler(begonnen, anna, mitBankdetails = true)
        val rahmen = Bankrahmen(sicht)
        assertEquals(0, rahmen.plaetze)
        assertEquals(2, rahmen.laufzeit(sicht.eigeneWirtschaft.offeneEigeneAnleihen.single()))
        val aktion = SpielAktion.AnleiheAufstocken(anna, nummer, Geld.cent(175), 500, 2,
            AnleiheZeichnung("Anna", AnleiheUnterschriften("Anna", AnleiheUnterschriften.BANK)), Geld.cent(9))
        val nachher = engine.anwenden(begonnen, aktion).getOrThrow().zustand
        val neu = nachher.anleihen.values.single()
        assertEquals(2, neu.laufzeitRunden)
        assertEquals(Geld.cent(9), AnleihenAuswertung.zinszahlung(neu))
        assertEquals(nummer, nachher.anleiheVertraege.single().abgeloest)
        assertEquals(papier.nennwert - Geld.cent(25), nachher.frei(anna).geld)
        val faellig = begonnen.zugStatus!!.prozug.verbindlichkeiten.single()
        assertTrue(nachher.zugStatus!!.prozug.verbindlichkeiten.isEmpty())
        assertEquals(Geld.cent(25), nachher.bankkonto)
        assertEquals(0, neu.geleisteteZinszahlungen)
        val zahlung = SpielEreignis.VerbindlichkeitBeglichen(2, faellig.id)
        assertTrue(runCatching { ProzugRegelwerk.verbindlichkeitBegleichen(nachher, zahlung) }.isFailure)
        assertEquals(Geld.cent(9), AnleihenAuswertung.faelligeVerbindlichkeiten(nachher.copy(rundenzähler = 3), anna, 3).single().betrag)

        val plan = PhasenPlan(anna, 2, ZugPhase.Zug, 0)
        val vorher = Einzelzug.auswerten(basis, plan, engine).vorschau
        val vorschau = BeobachtungsAuswertung.fuerSpieler(vorher, anna, mitBankdetails = true)
        assertEquals(Geld.cent(190), vorher.frei(anna).geld)
        assertEquals(Geld.cent(1), Bankrahmen(vorschau).minimum(vorschau.eigeneWirtschaft.offeneEigeneAnleihen.single()))
        assertTrue(AnleihenAuswertung.finanziertPflichten(vorher, nummer, papier.nennwert))
        val teiltilgung = aktion.copy(neuerNennwert = Geld.cent(1), zinsbetrag = Geld.cent(1))
        AnleihenAuswertung.pruefeEntwurf(vorher, teiltilgung).getOrThrow()
        val ergebnis = Einzelzug.auswerten(basis, plan.copy(eintraege = listOf(PlanEintrag("1", teiltilgung))), engine)
        assertTrue(ergebnis.konflikte.toString(), ergebnis.konflikte.isEmpty())
        assertEquals(Geld.cent(1), ergebnis.vorschau.frei(anna).geld)
        assertEquals(Geld.NULL, ergebnis.vorschau.entwurf!!.vorgemerkt)
        assertTrue(ergebnis.ereignisse.filterIsInstance<SpielEreignis.ZugplanGebucht>().single().zinsentfall)
    }

    @Test fun vorgemerkteTilgungWirdNurFuerDasAbgeloestePapierFreigegeben() {
        val alt = start(listOf(5)).kauf(2)
        val nummer = alt.bankAnleihen.single()
        val basis = alt.copy(aktiverSpieler = anna, rundenzähler = 4,
            zugStatus = ZugStatus(2, anna, ZugPhase.Zug)).neuesRegelprofil()
        val plan = PhasenPlan(anna, 2, ZugPhase.Zug, 0)
        val vorher = Einzelzug.auswerten(basis, plan, engine).vorschau
        val sicht = BeobachtungsAuswertung.fuerSpieler(vorher, anna, mitBankdetails = true)
        val rahmen = Bankrahmen(sicht)
        val papier = sicht.eigeneWirtschaft.offeneEigeneAnleihen.single()
        assertEquals(Geld.NULL, rahmen.frei)
        assertEquals(Geld.mark(2), rahmen.verfuegbar(papier))
        assertEquals(Geld.cent(1), rahmen.minimum(papier))
        val aktion = SpielAktion.AnleiheAufstocken(anna, nummer, Geld.cent(125), 500, 2,
            AnleiheZeichnung("Anna", AnleiheUnterschriften("Anna", AnleiheUnterschriften.BANK)), Geld.cent(7))
        AnleihenAuswertung.pruefeEntwurf(vorher, aktion).getOrThrow()
        val nachher = Einzelzug.auswerten(basis, plan.copy(eintraege = listOf(PlanEintrag("1", aktion))), engine)
        assertTrue(nachher.konflikte.toString(), nachher.konflikte.isEmpty())
        assertEquals(Geld.cent(125), nachher.vorschau.frei(anna).geld)
        assertEquals(Geld.cent(75), nachher.vorschau.bankkonto)
        assertEquals(Geld.NULL, nachher.vorschau.entwurf!!.vorgemerkt)
    }

    @Test fun grenzenFuerAlleGebaeudeUndReinesGleis() {
        for ((typ, grenze) in listOf(HAUPTBAHNHOF to 15, GROSSBAHNHOF to 8, GROSSHAFEN to 8,
            BAHNHOF to 5, HAFEN to 5, null to 2)) {
            val s = when (typ) {
                HAUPTBAHNHOF -> start(listOf(0))
                null -> start(listOf(5))
                else -> start(listOf(5), 5 to typ)
            }
            assertEquals(grenze, AnleihenAuswertung.bankangebote(s, anna).single().maxLaufzeit)
            assertEquals(1, s.kauf(grenze).bankAnleihen.size)
            assertTrue(engine.anwenden(s, emission(grenze + 1)).exceptionOrNull()?.message.orEmpty()
                .contains("$grenze Runden"))
        }
        val s = start(listOf(5))
        assertEquals(1, AnleihenAuswertung.freieGeschaeftsbankPlaetze(s, anna))
        val privat = engine.anwenden(s, emission(25).copy(erwerber = KontoId.Spieler(bert))).getOrThrow().zustand
        assertTrue(privat.bankAnleihen.isEmpty())
        val verkauf = SpielEreignis.AnleiheVerkauft(privat.anleihen.keys.single(), bert, KontoId.Bank, Geld.mark(2))
        val handel = privat.copy(aktiverSpieler = bert, zugStatus = privat.zugStatus!!.copy(spieler = bert),
            bankkonto = Geld.mark(10))
        val fehler = SpielRegelwerk.wendeAn(handel, verkauf).exceptionOrNull()?.message.orEmpty()
        assertTrue(fehler, fehler.contains("2 Runden"))
    }

    @Test fun bankAusserhalbDerRadienBrauchtEineEigeneErreichbareKante() {
        val s = start(listOf(5))
        val karte = requireNotNull(s.karte)
        val angebot = AnleihenAuswertung.bankangebote(s, anna).single()
        assertNull(angebot.anschluss)
        assertEquals(1, angebot.frei)
        assertEquals(2, angebot.maxLaufzeit)
        assertEquals(0, AnleihenAuswertung.freieGeschaeftsbankPlaetze(s.kauf(2), anna))
        assertTrue(engine.pruefe(s, emission(3)).isFailure)
        val fremd = karte.copy(belegung = karte.belegung.copy(kanten = karte.belegung.kanten.map {
            if (it.position in feld(5).kanten()) it.copy(erbautVon = bert) else it
        }))
        assertTrue(AnleihenAuswertung.bankangebote(s.copy(karte = fremd), anna).isEmpty())
        assertFalse(KartenAuswertung.kontrolliertGeschaeftsbank(fremd, feld(5), anna))
        assertTrue(engine.pruefe(s.copy(karte = fremd), emission(1)).isFailure)
    }

    @Test fun hoechsterBonusUndLaengsteLaufzeitZaehlenUnabhaengigUndOhneAddition() {
        val s = start(listOf(0, 1, 2, 3))
        val nachRing = AnleihenAuswertung.bankangebote(s, anna)
        assertEquals(listOf(3, 2, 2, 1), nachRing.map { it.plaetze })
        assertTrue(nachRing.all { it.maxLaufzeit == 15 })
        val ueberlappung = start(listOf(3), 3 to GROSSBAHNHOF)
        val angebot = AnleihenAuswertung.bankangebote(ueberlappung, anna).single()
        assertEquals(15, angebot.maxLaufzeit)
        assertEquals(ecke(0), angebot.anschluss?.position)
        assertEquals(3, angebot.plaetze)
        val kurz = start(listOf(0, 5)).kauf(2)
        assertEquals(feld(5), kurz.anleiheBankstandorte.values.single())
        assertEquals(3, AnleihenAuswertung.freieGeschaeftsbankPlaetze(kurz, anna))
    }

    @Test fun belagerungWechseltAnschlussOhneLaufendeVertraegeAnzutasten() {
        val s = start(listOf(5), 5 to GROSSBAHNHOF, 6 to BAHNHOF)
        val voll = s.kauf(8).kauf(7).kauf(6)
        assertEquals(3, voll.anleiheBankstandorte.values.count { it == feld(5) })
        assertTrue(engine.anwenden(voll, emission(1)).isFailure)
        val blockiert = voll.belagert(5)
        val ersatz = AnleihenAuswertung.bankangebote(blockiert, anna).single()
        assertEquals(5, ersatz.maxLaufzeit)
        assertEquals(ecke(6), ersatz.anschluss?.position)
        assertEquals(BAHNHOF, ersatz.anschluss?.typ)
        val sicht = BeobachtungsAuswertung.fuerSpieler(blockiert, anna, mitBankdetails = true)
        assertEquals(listOf(ersatz), sicht.bankangebote)
        assertEquals(2, ersatz.plaetze)
        assertEquals(0, ersatz.frei)
        assertEquals(voll.anleihen, blockiert.anleihen)
        assertTrue(engine.anwenden(blockiert, emission(1)).isFailure)
        val eine = s.kauf(8).belagert(5)
        val alt = eine.bankAnleihen.single()
        val neu = eine.kauf(5)
        assertEquals(eine.anleihen.getValue(alt), neu.anleihen.getValue(alt))
        assertEquals(0, AnleihenAuswertung.freieGeschaeftsbankPlaetze(neu, anna))
        val abloesung = SpielAktion.AnleiheAufstocken(anna, alt, Geld.mark(3), 500, 6)
        assertTrue(engine.anwenden(neu, abloesung).isFailure)
        val vorschlag = AktionsAuswertung.erlaubteAktionenVomTyp(neu, anna, SpielAktion.AnleiheAufstocken::class)
            .aktionen.filterIsInstance<SpielAktion.AnleiheAufstocken>().single { it.alteAnleihe == alt }
        assertEquals(5, vorschlag.laufzeitRunden)
        val ersetzt = engine.anwenden(neu, abloesung.copy(laufzeitRunden = 5)).getOrThrow().zustand
        assertEquals(2, ersetzt.anleiheBankstandorte.size)
        assertFalse(alt in ersetzt.anleihen)
        assertEquals(2, AnleihenAuswertung.bankangebote(eine.belagert(6), anna).single().maxLaufzeit)
        assertEquals(5, AnleihenAuswertung.bankangebote(start(listOf(2), 2 to BAHNHOF).belagert(0), anna)
            .single().maxLaufzeit)
    }

    @Test fun beiFaelligkeitWirdNurDerFreigewordenePlatzZumNeuenLimitVergeben() {
        val s = start(listOf(5), 5 to GROSSBAHNHOF, 6 to BAHNHOF).kauf(6).kauf(8).belagert(5)
        val fällig = s.copy(rundenzähler = 8, zugStatus = ZugStatus(2, anna, ZugPhase.Prozug))
        val begonnen = engine.anwenden(fällig, SpielAktion.ProzugBeginnen(2)).getOrThrow().zustand
        val tilgung = begonnen.zugStatus!!.prozug.verbindlichkeiten.single { it.id.art == VerbindlichkeitArt.RUECKKAUF }
        val verbleibend = s.anleihen.values.single { it.laufzeitRunden == 8 }
        val abloesung = SpielAktion.AnleiheAufstocken(anna, tilgung.id.anleihe, Geld.mark(3), 500, 6)
        assertTrue(engine.anwenden(begonnen, abloesung).isFailure)
        val neu = engine.anwenden(begonnen, abloesung.copy(laufzeitRunden = 5)).getOrThrow().zustand
        assertEquals(2, neu.bankAnleihen.size)
        assertTrue(tilgung.id in neu.zugStatus!!.prozug.beglicheneVerbindlichkeiten)
        val bezahlt = engine.anwenden(begonnen, SpielAktion.VerbindlichkeitBegleichen(2, tilgung.id))
            .getOrThrow().zustand
        assertEquals(verbleibend, bezahlt.anleihen.getValue(verbleibend.id))
        assertEquals(1, AnleihenAuswertung.freieGeschaeftsbankPlaetze(bezahlt, anna))
        assertTrue(engine.anwenden(bezahlt, emission(6)).isFailure)
        assertEquals(0, AnleihenAuswertung.freieGeschaeftsbankPlaetze(bezahlt.kauf(5), anna))
    }

    @Test fun neuverschuldungVerrechnetNurDieDifferenzAuchBeiVollemPlatzUndFaelligkeit() {
        val s = start(listOf(5)).kauf(2)
        val alt = s.bankAnleihen.single()
        val faellig = s.copy(rundenzähler = 4, zugStatus = ZugStatus(2, anna, ZugPhase.Prozug))
        val begonnen = engine.anwenden(faellig, SpielAktion.ProzugBeginnen(2)).getOrThrow().zustand
        assertFalse(AnleihenAuswertung.finanziertPflichten(s, alt, Geld.mark(2)))
        assertTrue(AnleihenAuswertung.finanziertPflichten(begonnen, alt, Geld.mark(1)))
        for (betrag in listOf(Geld.cent(125), Geld.mark(2), Geld.cent(375))) {
            val aktion = SpielAktion.AnleiheAufstocken(anna, alt, betrag, 500, 2)
            val ergebnis = engine.anwenden(begonnen, aktion).getOrThrow()
            val neu = ergebnis.zustand
            val id = neu.bankAnleihen.single()
            assertFalse(alt in neu.anleihen)
            assertEquals(mapOf(id to feld(5)), neu.anleiheBankstandorte)
            assertEquals(betrag, neu.anleihen.getValue(id).nennwert)
            assertEquals(begonnen.spieler.first().geldkonto + betrag - Geld.mark(2), neu.spieler.first().geldkonto)
            assertEquals(begonnen.bankkonto + maxOf(Geld.NULL, Geld.mark(2) - betrag), neu.bankkonto)
            assertEquals(listOf(alt), neu.zugStatus!!.prozug.beglicheneVerbindlichkeiten.map { it.anleihe })
            assertEquals(neu, SpielAblauf(begonnen, ergebnis.ereignisse).zustand)
        }
    }

    @Test fun teiltilgungBrauchtFreiesGeldUndEinePositiveNeueBankanleihe() {
        val s = start(listOf(5)).kauf(2)
        val knapp = s.copy(spieler = s.spieler.map { it.copy(geldkonto = Geld.cent(99)) })
        val aktion = SpielAktion.AnleiheAufstocken(anna, s.bankAnleihen.single(), Geld.mark(1), 500, 2)
        assertTrue(engine.anwenden(knapp, aktion).exceptionOrNull()?.message.orEmpty().contains("Eigenkapital"))
        assertTrue(engine.anwenden(s, aktion.copy(neuerNennwert = Geld.NULL)).isFailure)
        assertTrue(engine.anwenden(s, aktion.copy(laufzeitRunden = 4)).isFailure)
        val privat = engine.anwenden(start(listOf(5)), emission(2).copy(erwerber = KontoId.Spieler(bert)))
            .getOrThrow().zustand
        assertTrue(engine.anwenden(privat, aktion).isFailure)
    }

    @Test fun keinNeukaufOhneVerbindungOderBeiZerstoerterBank() {
        val s = start(listOf(5), 5 to GROSSBAHNHOF).kauf(8)
        val karte = requireNotNull(s.karte)
        val bank = karte.belegung.felder.single()
        for (belegung in listOf(
            karte.belegung.copy(kanten = emptyList()),
            karte.belegung.copy(felder = listOf(bank.copy(zustand = AnlagenZustand.ZERSTOERT))),
        )) {
            val stand = s.copy(karte = karte.copy(belegung = belegung))
            assertTrue(AnleihenAuswertung.bankangebote(stand, anna).isEmpty())
            assertTrue(engine.anwenden(stand, emission(1)).isFailure)
            assertEquals(s.anleihen, stand.anleihen)
            assertEquals(s.anleiheBankstandorte, stand.anleiheBankstandorte)
        }
    }

    @Test fun bankZeichnetVertragUndUnterschreibtRueckkaufAlsVerkaeufer() {
        val start = start(listOf(5))
        val bank = AnleiheUnterschriften.BANK
        val ausgabe = emission(2).copy(zeichnung = AnleiheZeichnung("Urkunde", AnleiheUnterschriften("Verkauf", bank)))
        val erste = engine.anwenden(start, ausgabe).getOrThrow().zustand
        val alt = erste.bankAnleihen.single()
        val neu = SpielAktion.AnleiheAufstocken(anna, alt, Geld.mark(2), 500, 2,
            AnleiheZeichnung("Neue Urkunde", AnleiheUnterschriften("Ablösung", bank)))
        val abgeloest = engine.anwenden(erste, neu).getOrThrow().zustand
        assertEquals(alt, abgeloest.anleiheVertraege.last().abgeloest)
        assertEquals(listOf("Urkunde", "Neue Urkunde"), abgeloest.anleiheVertraege.map { it.anleihe.emittentenZeichen })
        val kauf = SpielAktion.AnleiheFreiwilligZurueckkaufen(anna, abgeloest.bankAnleihen.single(), Geld.mark(2))
        assertTrue(engine.anwenden(abgeloest, kauf).isFailure)
        val fertig = engine.anwenden(abgeloest, kauf.copy(unterschriften = AnleiheUnterschriften(bank, "Kauf")))
            .getOrThrow().zustand
        val beleg = fertig.anleiheVertraege.last()
        assertTrue(fertig.anleihen.isEmpty() && fertig.bankAnleihen.isEmpty() && fertig.anleiheBankstandorte.isEmpty())
        assertEquals(AnleihenAuswertung.freieGeschaeftsbankPlaetze(start, anna),
            AnleihenAuswertung.freieGeschaeftsbankPlaetze(fertig, anna))
        assertEquals(3, fertig.anleiheVertraege.size)
        assertEquals(KontoId.Bank, beleg.verkaeufer)
        assertEquals("Kauf", beleg.unterschriften.kaeufer)
        assertEquals("Neue Urkunde", beleg.anleihe.emittentenZeichen)
    }

    @Test fun bereitsGebuchteDreiRundenAnleiheAmGleisBleibtLesbar() {
        val s = start(listOf(5)).copy(aktiverSpieler = anna)
        val kauf = engine.anwenden(s, emission(2)).getOrThrow().ereignisse.filterIsInstance<SpielEreignis.AnleiheEmittiert>().single()
        val alt = kauf.copy(anleihe = kauf.anleihe.copy(laufzeitRunden = 3, faelligkeitsRunde = 5))
        val buchung = SpielEreignis.ZugplanGebucht(1, listOf(Zugposten(null, alt)))
        val basis = s.neuesRegelprofil()
        val nachher = SpielRegelwerk.wendeAn(basis, buchung).getOrThrow()
        assertEquals(3, nachher.anleihen.values.single().laufzeitRunden)
        assertEquals(2, AnleihenAuswertung.bankangebote(nachher, anna).single().maxLaufzeit)
        assertTrue(SpielRegelwerk.wendeAn(basis, buchung.copy(standortpruefung = true)).isFailure)
    }

    @Test fun alteEreignisseBleibenLesbarUndNeueKaeufeWiederholbar() {
        val s = start(listOf(5))
        val kauf = engine.anwenden(s, emission(2)).getOrThrow()
        val e = kauf.ereignisse.filterIsInstance<SpielEreignis.AnleiheEmittiert>().single()
        assertTrue(e.mitStandortbonus)
        val json = Json.encodeToString(SpielEreignis.AnleiheEmittiert.serializer(), e)
        val neu = Json.decodeFromString(SpielEreignis.AnleiheEmittiert.serializer(), json)
        assertEquals(kauf.zustand, SpielAblauf(s, listOf(neu)).zustand)
        val altesEreignis = e.copy(anleihe = e.anleihe.copy(laufzeitRunden = 20, faelligkeitsRunde = 22), mitStandortbonus = false)
        val altesJson = Json.encodeToString(SpielEreignis.AnleiheEmittiert.serializer(), altesEreignis)
        assertFalse(altesJson.contains("mitStandortbonus"))
        val frueher = Json.decodeFromString(SpielEreignis.AnleiheEmittiert.serializer(), altesJson)
        assertFalse(frueher.mitStandortbonus)
        assertEquals(20, SpielRegelwerk.wendeAn(s, frueher).getOrThrow().anleihen.values.single().laufzeitRunden)
    }
}
