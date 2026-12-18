package de.teutonstudio.zentralbank.anwendung

import de.teutonstudio.zentralbank.fachlogik.aktion.SpielAktion
import de.teutonstudio.zentralbank.fachlogik.modell.*
import org.junit.Assert.*
import org.junit.Test

class BotAnleihenTest {
    private val ich = SpielerId("Anna")
    private val bot = SpielerId("Bert")
    private val dritte = SpielerId("Clara")
    private val papier = Anleihe(AnleiheId("fremd"), dritte, Geld.mark(70), 300, 5,
        emissionsRunde = 1, emittentenZeichen = "C")
    private val basis = SpielZustand(spieler = listOf(
        Spieler(ich, "Anna", geldkonto = Geld.mark(20), anleihen = listOf(papier.id)),
        Spieler(bot, "Bert", steuerung = SpielerSteuerung.BOT, geldkonto = Geld.mark(50)),
        Spieler(dritte, "Clara", steuerung = SpielerSteuerung.BOT, geldkonto = Geld.mark(100))),
        aktiverSpieler = ich, rundenzähler = 3, leitzins = Basispunkte(200),
        anleihen = mapOf(papier.id to papier), zugStatus = ZugStatus(7, ich, ZugPhase.Zug,
            ProzugStatus(begonnen = true))).neuesRegelprofil()

    private fun gebot(stand: SpielZustand = basis, nominal: Geld = Geld.mark(10), dauer: Int = 3) =
        stand.botAnleihenEinholen(ich, nominal, dauer).filterIsInstance<BotAnleiheGebot.Ausgabe>().single { it.kaeufer == bot }

    @Test fun laengereBindungUndGroessereBetraegeErhoehenDenZinsJeProfil() {
        val saetze = BotProfil.entries.associateWith { profil ->
            val stand = basis.copy(spieler = basis.spieler.map { if (it.id == bot) it.copy(botProfil = profil) else it })
            val angebot = gebot(stand)
            assertEquals(angebot, gebot(stand))
            assertTrue(gebot(stand, dauer = 1).zins.gesamt < angebot.zins.gesamt)
            assertTrue(gebot(stand, dauer = 5).zins.gesamt > angebot.zins.gesamt)
            assertTrue(gebot(stand, Geld.mark(5)).zins.gesamt < angebot.zins.gesamt)
            assertTrue(gebot(stand, Geld.mark(30)).zins.gesamt > angebot.zins.gesamt)
            assertEquals(gebot(stand, Geld.mark(40)), gebot(stand, Geld.mark(99)))
            angebot.zins.gesamt
        }
        assertTrue(saetze.getValue(BotProfil.VORSICHTIG) > saetze.getValue(BotProfil.WIRTSCHAFTSORIENTIERT))
        assertTrue(saetze.getValue(BotProfil.WIRTSCHAFTSORIENTIERT) > saetze.getValue(BotProfil.AGGRESSIV))
    }

    @Test fun nurSchuldenDesEmittentenZaehlenUndSchuldenstricheVerlierenAnGewicht() {
        val eigene = papier.copy(id = AnleiheId("eigene"), emittent = ich)
        val mitSchuld = basis.copy(anleihen = basis.anleihen + (eigene.id to eigene), bankAnleihen = listOf(eigene.id))
        val solvent = mitSchuld.copy(spieler = mitSchuld.spieler.map {
            if (it.id == ich) it.copy(geldkonto = Geld.mark(100)) else it
        })
        assertEquals(0, gebot().zins.bonitaet.wert)
        assertTrue(gebot(mitSchuld).zins.bonitaet.wert > gebot(solvent).zins.bonitaet.wert)
        assertTrue(gebot(solvent).zins.gesamt > gebot(basis.copy(spieler = solvent.spieler)).zins.gesamt)
        val ausfall = Schuldenstrich(ich, basis.rundenzähler, Geld.NULL, emptyList(), 0)
        val danach = basis.copy(schuldenstriche = listOf(ausfall))
        assertEquals(240, gebot(danach).zins.bonitaet.wert)
        assertEquals(0, gebot(danach.copy(schuldenstriche = listOf(ausfall.copy(spieler = dritte)))).zins.bonitaet.wert)
        assertEquals(0, gebot(danach.copy(rundenzähler = basis.rundenzähler + 10)).zins.bonitaet.wert)
    }

    @Test fun marktwertUndRestzinsenAendernBonitaetBeiGleichemNennwert() {
        val eigene = papier.copy(id = AnleiheId("schuld"), emittent = ich)
        val stand = basis.copy(anleihen = basis.anleihen + (eigene.id to eigene), bankAnleihen = listOf(eigene.id),
            marktpreise = Rohstoff.entries.associateWith { Geld.mark(10) })
        val mitBahnhof = stand.copy(karte = Spielkarte(id = "bonitaet", name = "Bonität", hexagon = KartenHexagon(radius = 2),
            belegung = KartenBelegung(ecken = listOf(EckBelegung(KartenEcke(0, 0), EckGebaeudeTyp.BAHNHOF, ich)))))
        val ohneZins = stand.copy(anleihen = stand.anleihen + (eigene.id to eigene.copy(zinsBasispunkte = 0)))
        val normal = gebot(stand).zins
        assertTrue(gebot(mitBahnhof).zins.bonitaet.wert < normal.bonitaet.wert)
        assertTrue(gebot(ohneZins).zins.bonitaet.wert < normal.bonitaet.wert)
        assertEquals(normal.gesamt + 100, gebot(stand.copy(leitzins = Basispunkte(300))).zins.gesamt)
    }

    @Test fun grosseBetraegeUndLaufzeitenBleibenAuchOhneDeckungBerechenbar() {
        val gross = Geld.cent(java.math.BigInteger.TEN.pow(35))
        val stand = basis.copy(spieler = basis.spieler.map {
            when (it.id) {
                bot -> it.copy(geldkonto = gross * 2)
                ich -> it.copy(geldkonto = Geld.NULL)
                else -> it
            }
        })
        val gebot = gebot(stand, gross, Int.MAX_VALUE - 4)
        assertEquals(0, gebot.zins.bonitaet.wert)
        assertEquals(240, gebot.zins.laufzeit.wert)
        assertEquals(270, gebot.zins.betrag.wert)
        assertEquals(710, gebot.entwurf.zinsBasispunkte)
        assertEquals((gross * 710).geteiltDurch(10_000), gebot.entwurf.zinsbetrag)
    }

    @Test fun weitereAusgabeBeruecksichtigtZugplanUndLehntAlteKonditionenAb() {
        val s = SpielSitzung(basis)
        val alt = gebot(s.vorschauZustand)
        val aktion = alt.entwurf.copy(zeichnung = AnleiheZeichnung("A", AnleiheUnterschriften("V", alt.zeichen)))
        s.planungsAktionAnwenden(aktion).getOrThrow()
        val neu = gebot(s.vorschauZustand)
        assertTrue(neu.zins.bonitaet.wert > alt.zins.bonitaet.wert)
        assertTrue(neu.zins.gesamt > alt.zins.gesamt)
        assertTrue(s.planungsAktionAnwenden(aktion).isFailure)
        s.planungsAktionAnwenden(neu.entwurf.copy(zeichnung = aktion.zeichnung)).getOrThrow()
        val geladen = s.alsGespeichertesSpiel(1).sitzung()
        geladen.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        assertEquals(listOf(alt.entwurf.zinsBasispunkte, neu.entwurf.zinsBasispunkte),
            geladen.zustand.anleiheVertraege.map { it.anleihe.zinsBasispunkte })
    }

    @Test fun jederBotBietetImRahmenSeinerMittelUndNurAufFremdePapiere() {
        val sitzung = SpielSitzung(basis)
        val angebote = sitzung.vorschauZustand.botAnleihenEinholen(ich)
        assertEquals(3, angebote.size)
        val neu = angebote.filterIsInstance<BotAnleiheGebot.Ausgabe>()
        assertEquals(mapOf(bot to Geld.mark(40), dritte to Geld.cent(8790)), neu.associate { it.kaeufer to it.preis })
        val kauf = angebote.filterIsInstance<BotAnleiheGebot.Weiterverkauf>().single()
        assertEquals(bot, kauf.kaeufer)
        assertEquals(papier, kauf.papier)
        assertEquals(Geld.mark(40), kauf.preis)
        assertTrue(sitzung.planFuer(ich)!!.eintraege.isEmpty())
        assertTrue(sitzung.vorschauZustand.anleiheVertraege.isEmpty())
        assertTrue(basis.botAnleihenEinholen(dritte).isEmpty())
    }

    @Test fun zeichnungBindetPreisZinsUndKaeuferUndVerringertDasNaechsteGebot() {
        val s = SpielSitzung(basis)
        val gebote = s.vorschauZustand.botAnleihenEinholen(ich, Geld.cent(2025), 3)
        val neu = gebote.filterIsInstance<BotAnleiheGebot.Ausgabe>().single { it.kaeufer == bot }
        assertEquals(Geld.cent(84), neu.entwurf.zinsbetrag)
        assertEquals(411, neu.entwurf.zinsBasispunkte)
        assertEquals(3, neu.entwurf.laufzeitRunden)
        val a = neu.entwurf.copy(zeichnung = AnleiheZeichnung("A", AnleiheUnterschriften("V", neu.zeichen)))
        assertTrue(s.planungsAktionAnwenden(a.copy(erloes = Geld.mark(21))).isFailure)
        assertTrue(s.planungsAktionAnwenden(a.copy(laufzeitRunden = 8)).isFailure)
        assertTrue(s.planungsAktionAnwenden(a.copy(zinsBasispunkte = 200, zinsbetrag = Geld.cent(41))).isFailure)
        assertTrue(s.planungsAktionAnwenden(a.copy(zinsBasispunkte = 0, zinsbetrag = Geld.NULL)).isFailure)
        assertTrue(s.planungsAktionAnwenden(a.copy(erwerber = KontoId.Spieler(dritte))).isFailure)
        s.planungsAktionAnwenden(a).getOrThrow()
        assertTrue(s.planungsAktionAnwenden(a).isFailure)
        assertTrue(s.legacyEreignisPlanen(gebote.filterIsInstance<BotAnleiheGebot.Weiterverkauf>()
            .single().vertrag(ich, "V")).isFailure)
        val stand = s.alsGespeichertesSpiel(1).sitzung().vorschauZustand
        assertEquals(Geld.cent(4025), stand.frei(ich).geld)
        assertEquals(Geld.cent(1975), stand.botAnleihenEinholen(ich).first { it.kaeufer == bot }.preis)
        assertEquals(neu.zeichen, stand.anleiheVertraege.single().unterschriften.kaeufer)
    }

    @Test fun weiterverkaufBelaesstZinsUndWechseltNachAbschlussDenEigentuemer() {
        val s = SpielSitzung(basis)
        val angebot = s.vorschauZustand.botAnleihenEinholen(ich).filterIsInstance<BotAnleiheGebot.Weiterverkauf>().single()
        val vertrag = angebot.vertrag(ich, "Anna")
        assertTrue(s.legacyEreignisPlanen(vertrag.copy(unterschriften = AnleiheUnterschriften("Anna", "Fake"))).isFailure)
        s.legacyEreignisPlanen(vertrag).getOrThrow()
        assertTrue(s.planFuer(ich)!!.eintraege.single().fest)
        assertTrue(s.legacyEreignisPlanen(vertrag).isFailure)
        s.planungsAktionAnwenden(SpielAktion.ZugBeenden).getOrThrow()
        val stand = s.zustand
        assertEquals(listOf(papier.id), stand.spieler.single { it.id == bot }.anleihen)
        assertEquals(papier, stand.anleihen[papier.id])
        assertEquals(Geld.mark(60), stand.frei(ich).geld)
        assertEquals(Geld.mark(10), stand.frei(bot).geld)
    }

    @Test fun keineZusageBeiFaelligkeitFehlenderLiquiditaetOderAusscheiden() {
        val stand = basis.copy(anleihen = emptyMap(), spieler = basis.spieler.map { it.copy(anleihen = emptyList()) },
            ausgeschiedeneSpieler = setOf(dritte), ausscheidensReihenfolge = listOf(dritte))
        assertTrue(stand.botAnleihenEinholen(ich).single() is BotAnleiheGebot.Ausgabe)
        assertTrue(stand.copy(spieler = stand.spieler.map {
            if (it.id == bot) it.copy(geldkonto = Geld.mark(10)) else it
        }).botAnleihenEinholen(ich).isEmpty())
        val beiTilgung = basis.copy(rundenzähler = papier.faelligkeitsRunde).botAnleihenEinholen(ich)
        assertTrue(beiTilgung.none { it is BotAnleiheGebot.Weiterverkauf })
        assertEquals(Geld.mark(20), beiTilgung.single { it.kaeufer == dritte }.preis)
    }
}
